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
        addVisit("Boolean", this::visitBoolean);
        addVisit("Length", this::visitLength);
        addVisit("ArrayAccess", this::visitArrayAccess);
        addVisit("NewIntArray", this::visitNewIntArray);

        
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
    private OllirExprResult visitNewIntArray(JmmNode node, Void unused) {
        // 1) processar a expressão do tamanho
        OllirExprResult sizeRes = visit(node.getChild(0));
        // 2) criar um tmp onde guardar a nova array
        String tmp = ollirTypes.nextTemp();

        // 3) juntar a computação
        StringBuilder comp = new StringBuilder();
        comp.append(sizeRes.getComputation());
        comp.append(tmp)
                .append(".array.i32 :=.array.i32 new(array, ")
                .append(sizeRes.getCode())
                .append(").array.i32;\n");

        // 4) retornar o código e o nome do tmp
        return new OllirExprResult(tmp + ".array.i32", comp.toString());
    }


    private OllirExprResult visitBinExpr(JmmNode node, Void unused) {
        String op = node.get("op");
        
        // Special handling for logical AND
        if (op.equals("&&")) {
            return handleLogicalAnd(node);
        }
        
        // For other binary operations
        JmmNode leftNode = node.getChild(0);
        JmmNode rightNode = node.getChild(1);
        
        OllirExprResult leftResult = visit(leftNode);
        OllirExprResult rightResult = visit(rightNode);
        
        StringBuilder computation = new StringBuilder();
        computation.append(leftResult.getComputation());
        computation.append(rightResult.getComputation());
        
        // Determine the result type
        String resultType;
        if (op.equals("<") || op.equals("<=") || op.equals(">") || op.equals(">=") || op.equals("&&")) {
            resultType = "bool";
        } else {
            resultType = "i32"; // Default to i32 for arithmetic operations
        }
        
        // Generate a temporary variable for the result
        String tempVar = ollirTypes.nextTemp();
        
        computation.append(tempVar).append(".").append(resultType)
            .append(" :=.").append(resultType).append(" ")
            .append(leftResult.getCode()).append(" ")
            .append(getOllirOp(op)).append(".").append(resultType).append(" ")
            .append(rightResult.getCode()).append(";\n");
        
        return new OllirExprResult(tempVar + "." + resultType, computation.toString());
    }
    
    private OllirExprResult handleLogicalAnd(JmmNode node) {
        // Get left and right operands
        JmmNode leftNode = node.getChild(0);
        JmmNode rightNode = node.getChild(1);
        
        // Generate unique labels and temp variable
        String tempVar = "andTmp" + ollirTypes.nextUniqueId();
        String thenLabel = "then" + ollirTypes.nextUniqueId();
        String endifLabel = "endif" + ollirTypes.nextUniqueId();
        
        StringBuilder computation = new StringBuilder();
        
        // Visit left operand
        OllirExprResult leftResult = visit(leftNode);
        computation.append(leftResult.getComputation());
        
        // Short-circuit evaluation
        computation.append("if (").append(leftResult.getCode()).append(") goto ").append(thenLabel).append(";\n");
        computation.append(tempVar).append(".bool :=.bool 0.bool;\n");
        computation.append("goto ").append(endifLabel).append(";\n");
        computation.append(thenLabel).append(":\n\n");
        
        // Visit right operand
        OllirExprResult rightResult = visit(rightNode);
        computation.append(rightResult.getComputation());
        
        // Set result based on right operand
        computation.append(tempVar).append(".bool :=.bool ").append(rightResult.getCode()).append(";\n");
        computation.append(endifLabel).append(":\n");
        
        return new OllirExprResult(tempVar + ".bool", computation.toString());
    }

    private String getOllirOp(String op) {
        return switch (op) {
            case "+" -> "+";
            case "-" -> "-";
            case "*" -> "*";
            case "/" -> "/";
            case "<" -> "<";
            case "<=" -> "<=";
            case ">" -> ">";
            case ">=" -> ">=";
            case "&&" -> "&&";
            default -> op;
        };
    }

        private OllirExprResult visitVarRef(JmmNode node, Void unused) {
            String varName = node.get("name");
            // 1) tipo por omissão
            String typeString = "i32";

            // 2) saber em que método estamos
            String methodName = getCurrentMethod(node);

            // 3) tentar variáveis locais (null‐safe)
            var locals = table.getLocalVariables(methodName);
            if (locals != null) {
                for (var localVar : locals) {
                    if (localVar.getName().equals(varName)) {
                        typeString = ollirTypes.toOllirType(localVar.getType());
                        return new OllirExprResult(varName + "." + typeString);
                    }
                }
            }

            // 4) tentar parâmetros (null‐safe)
            var params = table.getParameters(methodName);
            if (params != null) {
                for (var param : params) {
                    if (param.getName().equals(varName)) {
                        typeString = ollirTypes.toOllirType(param.getType());
                        return new OllirExprResult(varName + "." + typeString);
                    }
                }
            }

            // 5) tentar campos da classe
            for (var field : table.getFields()) {
                if (field.getName().equals(varName)) {
                    typeString = ollirTypes.toOllirType(field.getType());
                    
                    // Generate a temporary variable for storing the field value
                    String tempVar = ollirTypes.nextTemp();
                    String computation = tempVar + "." + typeString + " :=." + typeString + 
                        " getfield(this, " + varName + "." + typeString + ")." + typeString + ";\n";
                    
                    return new OllirExprResult(tempVar + "." + typeString, computation);
                }
            }

            // 6) fallback
            return new OllirExprResult(varName + "." + typeString);
        }

        /**
         * Sobe na árvore até encontrar o nó de declaração de método
         * (o Kind correto é METHOD_DECL.toString() == "MethodDecl").
         */
        private String getCurrentMethod(JmmNode node) {
            JmmNode curr = node;
            String methodKind = METHOD_DECL.toString(); // normalmente "MethodDecl"
            while (curr != null) {
                // Depura para veres o que vem aqui:
                System.out.println("[DEBUG getCurrentMethod] visiting kind = " + curr.getKind());
                if (curr.getKind().equals(methodKind)) {
                    String name = curr.get("name");
                    System.out.println("[DEBUG getCurrentMethod] found method = " + name);
                    return name;
                }
                curr = curr.getParent();
            }
            System.out.println("[DEBUG getCurrentMethod] nenhum método encontrado, a definir 'main'");
            return "main";
        }

    private OllirExprResult visitLength(JmmNode node, Void unused) {
        JmmNode arrayNode = node.getChild(0);
        
        // Visit array to get its OLLIR representation
        OllirExprResult arrayResult = visit(arrayNode);
        
        StringBuilder computation = new StringBuilder();
        computation.append(arrayResult.getComputation());
        
        // Generate a temporary variable for the length result
        String tempVar = ollirTypes.nextTemp();
        
        computation.append(tempVar).append(".i32")
            .append(" :=.i32 ")
            .append("arraylength(").append(arrayResult.getCode()).append(").i32")
            .append(";\n");
        
        return new OllirExprResult(tempVar + ".i32", computation.toString());
    }

    private OllirExprResult visitArrayAccess(JmmNode node, Void unused) {
        JmmNode arrayNode = node.getChild(0);
        JmmNode indexNode = node.getChild(1);
        
        // Visit array and index to get their OLLIR representations
        OllirExprResult arrayResult = visit(arrayNode);
        OllirExprResult indexResult = visit(indexNode);
        
        StringBuilder computation = new StringBuilder();
        computation.append(arrayResult.getComputation());
        computation.append(indexResult.getComputation());
        
        // Generate a temporary variable for the array access result
        String tempVar = ollirTypes.nextTemp();
        
        // Determine the element type (remove array part from array type)
        String arrayType = arrayResult.getCode();
        String elementType = "i32"; // Default to i32 for int arrays
        
        computation.append(tempVar).append(".").append(elementType)
            .append(" :=.").append(elementType).append(" ")
            .append(arrayResult.getCode()).append("[")
            .append(indexResult.getCode()).append("].")
            .append(elementType).append(";\n");
        
        return new OllirExprResult(tempVar + "." + elementType, computation.toString());
    }

    private OllirExprResult visitBoolean(JmmNode node, Void unused) {
        String value = node.get("value");
        // Convert "true" to 1 and "false" to 0 for OLLIR
        String boolValue = value.equals("true") ? "1" : "0";
        return new OllirExprResult(boolValue + ".bool", "");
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
