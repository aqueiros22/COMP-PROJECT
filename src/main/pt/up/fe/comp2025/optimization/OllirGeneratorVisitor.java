package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.ast.TypeUtils;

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
        addVisit("WhileStmt", this::visitWhileStmt);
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
    private String visitType(JmmNode node, Void unused) {
        var typeName = node.get("name");
        var isArray = node.getBoolean("isArray", false);
        if (isArray) {
            return "array." + typeName;
        }
        return typeName;
    }


    private String visitImportDecl(JmmNode node, Void unused) {
        StringBuilder importName = new StringBuilder("import ");
        String name = node.get("name");
        if (name != null) {
            name = name.replaceAll("[\\[\\]]", "");
            importName.append(name);
        } else {
            String id = node.get("ID");
            if (id != null) {
                importName.append(id);
            } else {
                System.err.println("Warning: Could not find import name in node: " + node);
            }
        }
        importName.append(";\n");
        return importName.toString();
    }
    private String visitMethodDecl(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        boolean isStatic = node.getBoolean("isStatic", false);
        boolean isPublic = node.getBoolean("isPublic", false);
        String name = node.get("name");
        
        // Set the current method for use in other visitor methods
        this.currentMethod = name;
        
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
        }

        // Name already retrieved above
        code.append(name);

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
        String loopLabel = ollirTypes.nextLabel("loop");
        String endLabel = ollirTypes.nextLabel("endloop");
        
        StringBuilder code = new StringBuilder();
        
        // Add the loop label
        code.append(loopLabel).append(":").append(NL);
        
        // Add any computation needed for the condition
        code.append(condition.getComputation());
        
        // Generate the condition check and conditional branch
        code.append("if (").append(condition.getCode()).append(") goto ").append(loopLabel).append("_body;").append(NL);
        
        // Add goto to exit the loop when condition is false
        code.append("goto ").append(endLabel).append(";").append(NL);
        
        // Generate the loop body with its label
        code.append(loopLabel).append("_body:").append(NL);
        JmmNode body = node.getChild(1);
        String bodyCode = visit(body);
        code.append(bodyCode);
        
        // Jump back to the condition check
        code.append("goto ").append(loopLabel).append(";").append(NL);
        
        // Add the end label
        code.append(endLabel).append(":").append(NL);
        
        return code.toString();
    }

    private String visitMethodCall(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        
        // Get the object and method name
        JmmNode object = node.getChild(0);
        String methodName = node.get("name");
        
        // Generate code for the object
        OllirExprResult objectResult = exprVisitor.visit(object);
        code.append(objectResult.getComputation());
        
        // Generate code for the arguments
        StringBuilder argsCode = new StringBuilder();
        for (int i = 1; i < node.getNumChildren(); i++) {
            JmmNode arg = node.getChild(i);
            OllirExprResult argResult = exprVisitor.visit(arg);
            code.append(argResult.getComputation());
            
            if (i > 1) {
                argsCode.append(", ");
            }
            argsCode.append(argResult.getCode());
        }
        
        // Determine if this is a static or virtual method call
        boolean isStatic = false;
        
        if (object.getKind().equals("Var")) {
            String objectName = object.get("name");
            // Check if the object is an import (likely a static call)
            for (String importName : table.getImports()) {
                if (importName.contains(objectName)) {
                    isStatic = true;
                    break;
                }
            }
        }
        
        // Generate the method call
        String invokeType = isStatic ? "invokestatic" : "invokevirtual";
        code.append(invokeType).append("(")
            .append(isStatic ? object.get("name") : objectResult.getCode()).append(", \"")
            .append(methodName).append("\"");
        
        // Add arguments if any
        if (node.getNumChildren() > 1) {
            code.append(", ").append(argsCode);
        }
        
        // Assume void return type for now
        code.append(").V").append(END_STMT);
        
        return code.toString();
    }
    private String visitLiteral(JmmNode node, Void unused) {
        var value = node.get("value");
        return value;
    }
    private String visitArrayDecl(JmmNode node, Void unused) {
        var arrayName = node.get("name");
        var sizeExpr = exprVisitor.visit(node.getChild(0));
        StringBuilder code = new StringBuilder();
        code.append(sizeExpr.getComputation());
        code.append(arrayName)
                .append(".array.i32 :=.array.i32 new(array, ")
                .append(sizeExpr.getCode())
                .append(").array.i32")
                .append(END_STMT);
        return code.toString();
    }
    
    private String visitNewIntArray(JmmNode node, Void unused) {
        // Get the size expression for the array
        var sizeExpr = exprVisitor.visit(node.getChild(0));
        StringBuilder code = new StringBuilder();
        
        // Add any computation needed for the size expression
        code.append(sizeExpr.getComputation());
        
        // Generate a temporary variable for the new array
        String tempVar = ollirTypes.nextTemp();
        
        // Create the array with the specified size
        code.append(tempVar)
                .append(".array.i32 :=.array.i32 new(array, ")
                .append(sizeExpr.getCode())
                .append(").array.i32")
                .append(END_STMT);
        
        return code.toString();
    }
    private String visitArrayAccess(JmmNode node, Void unused) {
        // This method handles array access as an expression
        // For array access as part of an assignment, we handle it in visitAssignStmt
        
        // Get the array object and index
        JmmNode arrayNode = node.getChild(0);
        JmmNode indexNode = node.getChild(1);
        
        // Use the expression visitor to generate code for array access
        OllirExprResult result = exprVisitor.visit(node);
        
        return result.getComputation() + result.getCode() + END_STMT;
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
                    break;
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
        var typeCode = ollirTypes.toOllirType(typeNode);
        var id = node.get("name");
        // Format parameter with a single dot
        return id + "." + typeCode.replace(".", ""); 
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
        String importName = node.get("name");
        // Remove any brackets from the import name
        importName = importName.replace("[", "").replace("]", "");
        code.append("import ").append(importName).append(";").append(NL);
        return code.toString();
    }
}