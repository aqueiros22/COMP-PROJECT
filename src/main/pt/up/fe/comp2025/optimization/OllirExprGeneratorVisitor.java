package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.PreorderJmmVisitor;
import pt.up.fe.comp2025.ast.TypeUtils;

import static pt.up.fe.comp2025.ast.Kind.*;

/**
 * Generates OLLIR code from JmmNodes that are expressions.
 */
public class OllirExprGeneratorVisitor extends PreorderJmmVisitor<Void, OllirExprResult> {

    private static final String SPACE = " ";
    private static final String ASSIGN = ":=";
    private final String END_STMT = ";\n";

    private final SymbolTable table;

    private final TypeUtils types;
    private final OptUtils ollirTypes;


    public OllirExprGeneratorVisitor(SymbolTable table) {
        this.table = table;
        this.types = new TypeUtils(table);
        this.ollirTypes = new OptUtils(types);
    }


    @Override
    protected void buildVisitor() {
        addVisit("Var", this::visitVarRef);
        addVisit("BinaryExpr", this::visitBinExpr);
        addVisit("Integer", this::visitInteger);
        addVisit("Length", this::visitLength);
        
        setDefaultVisit(this::defaultVisit);
    }


    private OllirExprResult visitInteger(JmmNode node, Void unused) {
        var intType = TypeUtils.newIntType();
        String ollirIntType = ollirTypes.toOllirType(intType);
        
        String value = node.hasAttribute("value") ? node.get("value") : 
                      (node.hasAttribute("val") ? node.get("val") : "0");
                      
        String code = value + "." + ollirIntType;
        return new OllirExprResult(code);
    }


    private OllirExprResult visitBinExpr(JmmNode node, Void unused) {
        var lhs = visit(node.getChild(0));
        var rhs = visit(node.getChild(1));

        StringBuilder computation = new StringBuilder();

        computation.append(lhs.getComputation());
        computation.append(rhs.getComputation());

        // Determine the result type based on the operation
        String op = node.get("op");
        String resOllirType;
        
        // Comparison and logical operators return boolean
        if (op.equals("<") || op.equals("<=") || op.equals(">") || op.equals(">=") || 
            op.equals("==") || op.equals("!=") || op.equals("&&") || op.equals("||")) {
            resOllirType = "bool";
        } else {
            // Arithmetic operators return the same type as operands
            Type resType = types.getExprType(node);
            resOllirType = ollirTypes.toOllirType(resType);
        }
        
        // For direct use in if statements, just return the expression without temp variable
        String code = lhs.getCode() + " " + op + "." + resOllirType + " " + rhs.getCode();
        
        return new OllirExprResult(code);
    }


    private OllirExprResult visitVarRef(JmmNode node, Void unused) {
        var id = node.get("name");
        Type type = types.getExprType(node);
        String ollirType = ollirTypes.toOllirType(type);

        // Format variable reference with correct type
        String code = id + "." + ollirType;

        return new OllirExprResult(code);
    }

    private OllirExprResult visitLength(JmmNode node, Void unused) {
        // Get the array object
        JmmNode arrayNode = node.getChild(0);
        OllirExprResult arrayResult = visit(arrayNode);
        
        StringBuilder computation = new StringBuilder();
        computation.append(arrayResult.getComputation());
        
        // Generate a temporary variable to store the length result
        String tempVar = "tmp" + (Math.abs(node.hashCode()) % 1000);
        
        computation.append(tempVar).append(".i32 :=.i32 arraylength(")
            .append(arrayResult.getCode())
            .append(").i32;\n");
        
        return new OllirExprResult(tempVar + ".i32", computation.toString());
    }

    /**
     * Default visitor. Visits every child node and return an empty result.
     * This prevents NullPointerException when encountering unhandled node types.
     *
     * @param node
     * @param unused
     * @return
     */
    private OllirExprResult defaultVisit(JmmNode node, Void unused) {
        System.out.println("Using default visitor for node of kind: " + node.getKind());

        if (node.getKind().equals("IntLiteral") || 
            node.getKind().equals("INTEGER") || 
            node.getKind().equals("Integer")) {
            
            return visitInteger(node, unused);
        }

        for (var child : node.getChildren()) {
            visit(child);
        }

        return OllirExprResult.EMPTY;
    }

}
