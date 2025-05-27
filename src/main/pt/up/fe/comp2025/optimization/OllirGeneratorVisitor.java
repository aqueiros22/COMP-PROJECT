package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.ast.TypeUtils;

import java.util.List;
import java.util.stream.Collectors;

import static pt.up.fe.comp2025.ast.Kind.*;

/**
 * Generates OLLIR code from JmmNodes that are not expressions.
 */
public class OllirGeneratorVisitor extends AJmmVisitor<Void, String> {

    private static final String SPACE = " ";
    private static final String ASSIGN = ":=";
    private final String END_STMT = ";\n";
    private final String NL = "\n";
    private final String L_BRACKET = " {\n";
    private final String R_BRACKET = "}\n";


    private final SymbolTable table;
    private String currentMethod; // Track the current method being processed

    private final TypeUtils types;
    private final OptUtils ollirTypes;


    private final OllirExprGeneratorVisitor exprVisitor;

    public OllirGeneratorVisitor(SymbolTable table) {
        this.table = table;
        this.types = new TypeUtils(table);
        this.ollirTypes = new OptUtils(types);
        exprVisitor = new OllirExprGeneratorVisitor(table);
    }


    @Override
    protected void buildVisitor() {
        addVisit(PROGRAM.toString(), this::visitProgram);
        addVisit(CLASS_DECL.toString(), this::visitClass);
        addVisit(METHOD_DECL.toString(), this::visitMethodDecl);
        addVisit(VAR_DECL.toString(), this::visitVarDecl);
        addVisit(PARAM.toString(), this::visitParam);
        addVisit(IMPORT_DECL.toString(), this::visitImport);
        addVisit("ReturnStmt", this::visitReturn);
        addVisit("If", this::visitIfStmt);
        addVisit("While", this::visitWhileStmt);
        addVisit("AssignStmt", this::visitAssignStmt);
        addVisit("ExprStmt", this::visitExprStmt);
        addVisit("Length", this::visitLength);
        addVisit("NewObject", this::visitNewObject);
        addVisit("SimpleOrBlock", this::visitSimpleOrBlock);
        addVisit("ScopeStmt", this::visitScopeStmt);
        addVisit("Block", this::visitBlock);
        addVisit("MethodCall", this::visitMethodCall);

        
        setDefaultVisit(this::defaultVisit);
    }


    private String visitMethodDecl(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        boolean isStatic = node.getBoolean("isStatic", false);
        boolean isPublic = node.getBoolean("isPublic", false);
        String name = node.get("name");
        
        // Set the current method for use in other visitor methods
        this.currentMethod = name;
        
        // Check if this method has varargs
        boolean hasVarargs = false;
        var parameters = table.getParameters(currentMethod);
        if (!parameters.isEmpty()) {
            hasVarargs = parameters.get(parameters.size() - 1).getType().isArray();
        }
        
        // Special case for main method - use "public static" order
        if (name.equals("main") && isStatic && isPublic) {
            code.append(".method public static ");
        } else {
            code.append(".method ");
            if (isStatic) {
                code.append("static ");
            }
            if (isPublic) {
                code.append("public ");
            }
            // Add the varargs keyword if this is a varargs method
            if (hasVarargs) {
                code.append("varargs ");
            }
        }

        // Name already retrieved above - add quotes for varargs methods
        if (hasVarargs) {
            code.append("\"").append(name).append("\"");
        } else {
            code.append(name);
        }

        var paramsCode = node.getChildren(PARAM).stream()
                .map(this::visit)
                .collect(Collectors.joining(", "));
        // Special case for main method - ensure it has the correct signature
        if (name.equals("main") && isStatic && paramsCode.isEmpty()) {
            paramsCode = "args.array.String";
        }
        code.append("(").append(paramsCode).append(")");

        var returnTypeNode = node.getChildren(TYPE).get(0);
        String returnType = ollirTypes.toOllirType(returnTypeNode);
        
        // Special handling for array return types
        if (returnTypeNode.getBoolean("isArray", false)) {
            // Make sure array types are correctly formatted as .array.i32
            returnType = "array." + ollirTypes.toOllirType(new Type(returnTypeNode.get("name"), false));
        }
        
        // Append the return type with a dot
        code.append(".").append(returnType).append(" {").append(NL);

        // Skip local variable declarations in OLLIR output
        // Local variables should not appear in the OLLIR code

        // Add method body statements (excluding VarDecl, Type, and Param)
        node.getChildren().stream()
                .filter(n -> {
                    System.out.println("[visitMethodDecl] Found child for statement: " + n + ", Kind: " + n.getKind());
                    return !n.getKind().equals(VAR_DECL.toString()) &&
                            !n.getKind().equals(TYPE.toString()) &&
                            !n.getKind().equals(PARAM.toString());
                })
                .forEach(stmt -> {
                    System.out.println("[visitMethodDecl] Visiting statement body: " + stmt + ", Kind: " + stmt.getKind());
                    code.append("   ").append(visit(stmt)).append(NL);
                });

        // Add return statement if not already present
        if (!hasReturnStatement(node)) {
            code.append("   ret.V;").append(NL);
        }

        code.append("}").append(NL);

        return code.toString();
    }

    private boolean hasReturnStatement(JmmNode methodNode) {
        return methodNode.getChildren().stream()
                .anyMatch(n -> n.getKind().equals("ReturnStmt"));
    }

    private String visitVarDecl(JmmNode node, Void unused) {
        System.out.println("[visitVarDecl] Visiting: " + node);
        var typeNode = node.getChildren(TYPE).get(0);
        var typeCode = ollirTypes.toOllirType(typeNode);
        var varName = node.get("name");

        String ollirCode = varName + "." + typeCode + END_STMT;
        System.out.println("[visitVarDecl] Generated OLLIR: " + ollirCode);
        return ollirCode;
    }

    private String visitReturn(JmmNode node, Void unused) {
        if (node.getNumChildren() == 0) {
            return "ret.V;" + NL;
        }

        JmmNode expr = node.getChild(0);
        
        // Get the return type of the current method
        Type returnType = table.getReturnType(currentMethod);
        String ollirReturnType = ollirTypes.toOllirType(returnType);
        
        // Visit the expression to get its OLLIR representation
        OllirExprResult exprResult = exprVisitor.visit(expr);
        
        StringBuilder code = new StringBuilder();
        code.append(exprResult.getComputation());
        code.append("ret.").append(ollirReturnType).append(" ")
            .append(exprResult.getCode()).append(";");
        
        return code.toString();
    }

    private String visitIfStmt(JmmNode node, Void unused) {
        // Get the condition expression
        JmmNode condNode = node.getChild(0);
        
        // Generate unique labels for this if statement
        String thenLabel = ollirTypes.nextLabel("then");
        String endifLabel = ollirTypes.nextLabel("endif");
        
        StringBuilder code = new StringBuilder();
        
        // Generate the condition computation
        OllirExprResult condition = exprVisitor.visit(condNode);
        code.append(condition.getComputation());
        
        // Determine the type of the condition
        String condType = "bool";
        if (condition.getCode().endsWith(".i32")) {
            condType = "i32";
        }
        
        // Generate the if statement
        code.append("if (").append(condition.getCode()).append(") goto ").append(thenLabel).append(";").append(NL);
        
        // Generate the else branch
        if (node.getNumChildren() > 2) {
            JmmNode elseNode = node.getChild(2);
            code.append(NL);
            code.append(visit(elseNode));
        }
        
        // Add goto to skip the then branch
        code.append("goto ").append(endifLabel).append(";").append(NL);
        
        // Generate the then branch
        code.append(thenLabel).append(":");
        code.append(NL);
        code.append(NL);
        JmmNode thenNode = node.getChild(1);
        code.append(visit(thenNode));
        code.append(endifLabel).append(":");
        code.append(NL);
        
        return code.toString();
    }

    private String visitWhileStmt(JmmNode node, Void unused) {
        var condition = exprVisitor.visit(node.getChild(0));

        // Generate unique labels for this while statement
        String loopLabel = ollirTypes.nextLabel("while");
        String endLabel = ollirTypes.nextLabel("endif");

        StringBuilder code = new StringBuilder();

        // Add the while loop start label
        code.append(loopLabel).append(":").append(NL);

        // Add the condition computation
        code.append(condition.getComputation());

        // Generate the negated condition branch
        code.append("if (!.bool ").append(condition.getCode()).append(") goto ").append(endLabel).append(";").append(NL);

        // Generate loop body
        JmmNode body = node.getChild(1);
        String bodyCode = visit(body);
        code.append(bodyCode);

        // Jump back to the start of the loop
        code.append("goto ").append(loopLabel).append(";").append(NL);

        // End of while loop
        code.append(endLabel).append(":").append(NL);

        return code.toString();
    }


    private String visitMethodCall(JmmNode node, Void unused) {
        // Use the expression visitor to handle method calls
        OllirExprResult result = exprVisitor.visit(node);
        return result.getComputation();
    }

    private String visitAssignStmt(JmmNode node, Void unused) {
        JmmNode lhs = node.getChild(0);
        JmmNode rhs = node.getChild(1);
        
        StringBuilder code = new StringBuilder();
        
        // Special handling for array assignments (a[i] = x)
        if (lhs.getKind().equals("ArrayAccess")) {
            JmmNode array = lhs.getChild(0);
            JmmNode index = lhs.getChild(1);
            
            // Generate code for array, index, and right-hand side
            OllirExprResult arrayResult = exprVisitor.visit(array);
            OllirExprResult indexResult = exprVisitor.visit(index);
            OllirExprResult rhsResult = exprVisitor.visit(rhs);
            
            code.append(arrayResult.getComputation());
            code.append(indexResult.getComputation());
            code.append(rhsResult.getComputation());
            
            // Determine the element type
            String elementType = "i32"; // Default to i32 for int arrays
            
            // Generate the array store instruction
            code.append(arrayResult.getCode())
                .append("[")
                .append(indexResult.getCode())
                .append("].")
                .append(elementType)
                .append(" :=.")
                .append(elementType)
                .append(" ")
                .append(rhsResult.getCode())
                .append(END_STMT);
            
            return code.toString();
        }
        
        // Handle regular assignment (a = x)
        // Get the variable name from the left-hand side
        String varName;
        if (lhs.getKind().equals("Var")) {
            varName = lhs.get("name");
        } else {
            // Unsupported LHS type
            return "// Unsupported assignment: " + lhs.getKind() + " = " + rhs.getKind() + END_STMT;
        }
        
        // Generate code for the right-hand side
        OllirExprResult rhsResult = exprVisitor.visit(rhs);
        code.append(rhsResult.getComputation());
        
        // Determine the type of the variable
        String typeString = null;
        
        // Check if it's a local variable
        boolean found = false;
        for (var localVar : table.getLocalVariables(currentMethod)) {
            if (localVar.getName().equals(varName)) {
                typeString = ollirTypes.toOllirType(localVar.getType());
                found = true;
                break;
            }
        }
        
        // If not found in locals, check parameters
        if (!found) {
            for (var param : table.getParameters(currentMethod)) {
                if (param.getName().equals(varName)) {
                    typeString = ollirTypes.toOllirType(param.getType());
                    found = true;
                    break;
                }
            }
        }
        
        // If still not found, check fields
        if (!found) {
            for (var field : table.getFields()) {
                if (field.getName().equals(varName)) {
                    typeString = ollirTypes.toOllirType(field.getType());
                    found = true;
                    
                    // Format: putfield(this, varName.type, rhsValue.type).V;
                    code.append("putfield(this, ")
                        .append(varName).append(".").append(typeString)
                        .append(", ")
                        .append(rhsResult.getCode())
                        .append(").V")
                        .append(END_STMT);
                        
                    return code.toString();
                }
            }
        }
        
        // Determine type based on the right-hand side if not found
        if (typeString == null) {
            if (rhs.getKind().equals("Boolean") || 
                (rhs.getKind().equals("BinaryExpr") && 
                 (rhs.get("op").equals("&&") || rhs.get("op").equals("||")))) {
                typeString = "bool";
            } else if (rhs.getKind().equals("NewObject")) {
                typeString = rhs.get("name");
            } else {
                typeString = "i32"; // Default to i32
            }
        }
        
        // Format: varName.type :=.type rhsValue;
        code.append(varName).append(".").append(typeString);
        code.append(SPACE);
        code.append(ASSIGN).append(".").append(typeString);
        code.append(SPACE);
        code.append(rhsResult.getCode());
        code.append(END_STMT);
        
        return code.toString();
    }


    private String visitParam(JmmNode node, Void unused) {
        var typeNode = node.getChildren(TYPE).get(0);
        boolean isArray = typeNode.getBoolean("isArray", false);
        
        String typeCode;
        if (isArray) {
            // For array types, use the array.type format
            String baseType = ollirTypes.toOllirType(new Type(typeNode.get("name"), false));
            typeCode = "array." + baseType;
        } else {
            typeCode = ollirTypes.toOllirType(typeNode);
        }
        
        var id = node.get("name");
        return id + "." + typeCode; 
    }


    private String visitClass(JmmNode node, Void unused) {
        System.out.println("Visiting CLASS_DECL node: " + node);
        StringBuilder code = new StringBuilder();
        code.append(NL);
        code.append(table.getClassName());
        if (table.getSuper() != null) {
            code.append(" extends ").append(table.getSuper());
        }
        code.append(L_BRACKET);
        code.append(NL);
        
        // Add field declarations
        for (var field : table.getFields()) {
            String fieldType = ollirTypes.toOllirType(field.getType());
            code.append(".field ").append(field.getName()).append(".").append(fieldType).append(END_STMT);
        }
        
        code.append(NL);
        code.append(buildConstructor());
        code.append(NL);
        for (var child : node.getChildren(METHOD_DECL)) {
            var result = visit(child);
            code.append(result);
        }
        code.append(R_BRACKET);
        return code.toString();
    }

    private String buildConstructor() {
        return """
                .construct %s().V {
                    invokespecial(this, "<init>").V;
                }
                """.formatted(table.getClassName());
    }


    private String visitProgram(JmmNode node, Void unused) {
        System.out.println("Visiting PROGRAM node: " + node);
        StringBuilder code = new StringBuilder();
        node.getChildren(IMPORT_DECL).forEach(importNode -> code.append(visit(importNode)));
        node.getChildren(CLASS_DECL).forEach(classNode -> code.append(visit(classNode)));
        return code.toString();
    }

    private String visitExprStmt(JmmNode node, Void unused) {
        // This handles expression statements like method calls
        if (node.getNumChildren() > 0) {
            JmmNode expr = node.getChild(0);
            
            // Special handling for method calls - we need to keep them in the OLLIR output
            if (expr.getKind().equals("MethodCall")) {
                OllirExprResult result = exprVisitor.visit(expr);
                return result.getComputation();
            }
            
            return visit(expr);
        }
        return "";
    }
    
    private String defaultVisit(JmmNode node, Void unused) {
        System.out.println("Unhandled node: " + node);
        return "";
    }

    private String visitLength(JmmNode node, Void unused) {
        // Get the array object
        JmmNode arrayNode = node.getChild(0);
        OllirExprResult arrayResult = exprVisitor.visit(arrayNode);
        
        // Generate a temporary variable to store the length result
        String tempVar = ollirTypes.nextTemp();
        
        StringBuilder code = new StringBuilder();
        code.append(arrayResult.getComputation());
        code.append(tempVar).append(".i32 :=.i32 arraylength(")
            .append(arrayResult.getCode())
            .append(").i32")
            .append(END_STMT);
        
        return code.toString();
    }

    private String visitNewObject(JmmNode node, Void unused) {
        String className = node.get("name");
        
        // Generate a temporary variable for the new object
        String tempVar = ollirTypes.nextTemp();
        
        StringBuilder code = new StringBuilder();
        
        // Create the new object
        code.append(tempVar).append(".").append(className)
            .append(" :=.").append(className)
            .append(" new(").append(className).append(").")
            .append(className).append(END_STMT);
        
        // Call the constructor
        code.append("invokespecial(").append(tempVar).append(".")
            .append(className).append(", \"<init>\").V").append(END_STMT);
        
        return code.toString();
    }

    private String visitSimpleOrBlock(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        
        // Process all children
        for (JmmNode child : node.getChildren()) {
            code.append(visit(child));
        }
        
        return code.toString();
    }

    private String visitScopeStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        
        // Process all children
        for (JmmNode child : node.getChildren()) {
            code.append(visit(child));
        }
        
        return code.toString();
    }

    private String visitBlock(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        
        // Process all children
        for (JmmNode child : node.getChildren()) {
            code.append(visit(child));
        }
        
        return code.toString();
    }

    private String visitImport(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        @SuppressWarnings("unchecked")
        List<String> parts = (List<String>) node.getObject("name");

        String importName = String.join(".", parts);

        code.append("import ").append(importName).append(";").append(NL);
        return code.toString();
    }

}