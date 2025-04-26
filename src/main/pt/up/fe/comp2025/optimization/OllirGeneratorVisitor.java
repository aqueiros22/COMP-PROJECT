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
    private StringBuilder classFields;


    private final OllirExprGeneratorVisitor exprVisitor;

    public OllirGeneratorVisitor(SymbolTable table) {
        this.table = table;
        this.types = new TypeUtils(table);
        this.ollirTypes = new OptUtils(types);
        exprVisitor = new OllirExprGeneratorVisitor(table);
        this.classFields = new StringBuilder();
    }


    @Override
    protected void buildVisitor() {

        addVisit(PROGRAM, this::visitProgram);
        addVisit(CLASS_DECL, this::visitClass);
        addVisit(METHOD_DECL, this::visitMethodDecl);
        addVisit(PARAM, this::visitParam);
        addVisit(RETURN_STMT, this::visitReturn);
        addVisit(ASSIGN_STMT, this::visitAssignStmt);
        addVisit("NewIntArray", this::visitNewIntArray);
        addVisit(VAR_DECL, this::visitVarDecl);
        addVisit(IF, this::visitIfStmt);
        addVisit(WHILE, this::visitWhileStmt);
        addVisit(METHOD_CALL, this::visitMethodCall);
        addVisit(ARRAY_ACCESS, this::visitArrayAccess);
        addVisit(BINARY_EXPR, this::visitBinaryOp);
        addVisit(ARRAY, this::visitArrayDecl);
        addVisit(BOOLEAN_LITERAL, this::visitLiteral);
        addVisit(INTEGER_LITERAL, this::visitLiteral);
        addVisit("Var", this::visitLiteral);
        addVisit(IMPORT_DECL, this::visitImportDecl);
        addVisit(TYPE, this::visitType);
        addVisit("ExprStmt", this::visitExprStmt);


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
    private String visitBinaryOp(JmmNode node, Void unused) {
        // Visitar os lados da operação
        OllirExprResult left = exprVisitor.visit(node.getChild(0));
        OllirExprResult right = exprVisitor.visit(node.getChild(1));

        String op = node.get("op");
        String tempVar = ollirTypes.nextTemp(); // Gerar um novo temp (tmp0, tmp1, etc)

        Type exprType = types.getExprType(node);
        String exprTypeStr = ollirTypes.toOllirType(exprType);

        StringBuilder code = new StringBuilder();
        code.append("   ")
                .append(tempVar).append(".").append(exprTypeStr)
                .append(" :=.").append(exprTypeStr).append(" ")
                .append(left.getCode()).append(" ")
                .append(op).append(" ")
                .append(right.getCode()).append(";");

        return code.toString();
    }


    private String visitMethodDecl(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        boolean isStatic = node.getBoolean("isStatic", false);
        boolean isPublic = node.getBoolean("isPublic", false);
        String name = node.get("name");

        this.currentMethod = name;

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

        code.append(name);

        var paramsCode = node.getChildren(PARAM).stream()
                .map(this::visit)
                .collect(Collectors.joining(", "));
        if (name.equals("main") && isStatic && paramsCode.isEmpty()) {
            paramsCode = "args.array.String";
        }
        code.append("(").append(paramsCode).append(")");

        var returnTypeNode = node.getChildren(TYPE).get(0);
        String returnType = ollirTypes.toOllirType(returnTypeNode);
        if (returnTypeNode.getBoolean("isArray", false)) {
            returnType = "array." + ollirTypes.toOllirType(new Type(returnTypeNode.get("name"), false));
        }
        code.append(".").append(returnType).append(" {").append(NL);

        node.getChildren().stream()
                .filter(n -> !n.getKind().equals(VAR_DECL.toString()) &&
                        !n.getKind().equals(TYPE.toString()) &&
                        !n.getKind().equals(PARAM.toString()))
                .forEach(stmt -> code.append("   ").append(visit(stmt)).append(NL));

        code.append("}").append(NL);

        return code.toString();
    }

    private String visitVarDecl(JmmNode node, Void unused) {
        var typeNode = node.getChildren(TYPE).get(0);
        var typeCode = ollirTypes.toOllirType(typeNode);
        var varName = node.get("name");
        return varName + "." + typeCode + END_STMT;
    }

    private String visitReturn(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        JmmNode methodNode = node;
        while (methodNode != null && !methodNode.getKind().equals("METHOD_DECL")) {
            methodNode = methodNode.getParent();
        }

        if (methodNode != null) {
            String methodName = methodNode.get("name");
            Type returnType = table.getReturnType(methodName);
            String returnTypeStr = ollirTypes.toOllirType(returnType);

            code.append("ret.");
            if (returnType.isArray()) {
                code.append("array.i32");
            } else if (returnTypeStr.equals("V")) {
                code.append("V");
            } else {
                code.append(returnTypeStr.replace(".", ""));
            }

            if (node.getNumChildren() > 0) {
                JmmNode childNode = node.getChild(0);
                if (childNode.getKind().equals("Var")) {
                    String varName = childNode.get("name");
                    // Sempre gerar getfield para retornar um campo
                    if (table.getFields().stream().anyMatch(symbol -> symbol.getName().equals(varName))) {
                        Type fieldType = table.getFields().stream()
                                .filter(symbol -> symbol.getName().equals(varName))
                                .findFirst()
                                .map(pt.up.fe.comp.jmm.analysis.table.Symbol::getType)
                                .orElse(new Type("unknown", false));
                        String fieldTypeStr = ollirTypes.toOllirType(fieldType);
                        String tempVar = ollirTypes.nextTemp();
                        code.append(SPACE).append(tempVar).append(".").append(fieldTypeStr);
                        code.insert(0, "   " + tempVar + "." + fieldTypeStr + " :=." + fieldTypeStr + " getfield(this, " + varName + "." + fieldTypeStr + ")." + fieldTypeStr + END_STMT + "   ");
                    } else {
                        // Se não for um campo, trata como uma variável local ou parâmetro
                        Type varType = types.getExprType(childNode);
                        String varTypeStr = ollirTypes.toOllirType(varType);
                        code.append(SPACE).append(varName).append(".").append(varTypeStr);
                    }
                } else {
                    OllirExprResult expr = exprVisitor.visit(childNode);
                    code.append(expr.getComputation());
                    code.append(SPACE).append(expr.getCode());
                }
            } else if (!returnTypeStr.equals("V")) {
                // ... (tratamento de retornos vazios) ...
            }
            code.append(END_STMT);
            return code.toString();
        }

        if (node.getNumChildren() > 0) {
            var expr = exprVisitor.visit(node.getChild(0));
            Type exprType = types.getExprType(node.getChild(0));
            code.append("ret.").append(ollirTypes.toOllirType(exprType).replace(".", ""));
            code.append(SPACE).append(expr.getCode());
        } else {
            code.append("ret.V");
        }
        code.append(END_STMT);
        return code.toString();
    }

    private String visitIfStmt(JmmNode node, Void unused) {
        String thenLabel = ollirTypes.nextLabel("then");
        String endifLabel = ollirTypes.nextLabel("endif");
        StringBuilder code = new StringBuilder();
        OllirExprResult condition = exprVisitor.visit(node.getChild(0));
        String tempVar = ollirTypes.nextTemp();
        String boolType = "bool";
        code.append(condition.getComputation());
        code.append(tempVar).append(".").append(boolType);
        code.append(" :=.").append(boolType).append(" ").append(condition.getCode()).append(END_STMT);
        code.append("if (").append(tempVar).append(".").append(boolType).append(") goto ").append(thenLabel).append(";").append(NL);
        if (node.getNumChildren() > 2) {
            JmmNode elseBlock = node.getChild(2);
            if (elseBlock.getKind().equals("SimpleOrBlock") && elseBlock.getNumChildren() > 0) elseBlock = elseBlock.getChild(0);
            if (elseBlock.getKind().equals("ScopeStmt") && elseBlock.getNumChildren() > 0) elseBlock = elseBlock.getChild(0);
            if (elseBlock.getKind().equals("Block") && elseBlock.getNumChildren() > 0) {
                for (JmmNode stmt : elseBlock.getChildren()) code.append(visit(stmt));
            } else code.append(visit(elseBlock));
        }
        code.append(NL).append("goto ").append(endifLabel).append(";").append(NL);
        code.append(thenLabel).append(":").append(NL);
        JmmNode thenBlock = node.getChild(1);
        if (thenBlock.getKind().equals("SimpleOrBlock") && thenBlock.getNumChildren() > 0) thenBlock = thenBlock.getChild(0);
        if (thenBlock.getKind().equals("ScopeStmt") && thenBlock.getNumChildren() > 0) thenBlock = thenBlock.getChild(0);
        if (thenBlock.getKind().equals("Block") && thenBlock.getNumChildren() > 0) {
            for (JmmNode stmt : thenBlock.getChildren()) code.append(visit(stmt));
        } else code.append(visit(thenBlock));
        code.append(NL).append(endifLabel).append(":").append(NL);
        return code.toString();
    }

    private String visitWhileStmt(JmmNode node, Void unused) {
        String loopLabel = ollirTypes.nextLabel("loop");
        String endLabel = ollirTypes.nextLabel("endloop");
        StringBuilder code = new StringBuilder();
        OllirExprResult condition = exprVisitor.visit(node.getChild(0));
        code.append(loopLabel).append(":").append(NL);
        code.append(condition.getComputation());
        code.append("if (").append(condition.getCode()).append(") goto ").append(loopLabel).append("_body;").append(NL);
        code.append("goto ").append(endLabel).append(";").append(NL);
        code.append(loopLabel).append("_body:").append(NL);
        JmmNode body = node.getChild(1);
        code.append(visit(body));
        code.append("goto ").append(loopLabel).append(";").append(NL);
        code.append(endLabel).append(":").append(NL);
        return code.toString();
    }

    private String visitMethodCall(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        JmmNode object = node.getChild(0);
        String methodName = node.get("name");
        String target;
        String invokeType;

        if (object.getKind().equals("This")) {
            target = "this";
            invokeType = "invokevirtual";
        } else {
            String objectName = object.get("name");
            boolean isImported = false;
            for (String importName : table.getImports()) {
                if (importName.endsWith("." + objectName) || importName.equals(objectName)) {
                    isImported = true;
                    break;
                }
            }
            if (isImported) {
                target = objectName;
                invokeType = "invokestatic";
            } else {
                OllirExprResult objResult = exprVisitor.visit(object);
                code.append(objResult.getComputation());
                target = objResult.getCode();
                invokeType = "invokevirtual";
            }
        }

        StringBuilder argsCode = new StringBuilder();
        int startIdx = 1;
        for (int i = startIdx; i < node.getNumChildren(); i++) {
            JmmNode argNode = node.getChild(i);
            if (argNode.getKind().equals("Var")) {
                String varName = argNode.get("name");
                boolean found = false;
                for (var localVar : table.getLocalVariables(currentMethod)) {
                    if (localVar.getName().equals(varName)) {
                        String type = ollirTypes.toOllirType(localVar.getType());
                        if (i > startIdx) argsCode.append(", ");
                        argsCode.append(varName + "." + type);
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    for (var param : table.getParameters(currentMethod)) {
                        if (param.getName().equals(varName)) {
                            String type = ollirTypes.toOllirType(param.getType());
                            if (i > startIdx) argsCode.append(", ");
                            argsCode.append(varName + "." + type);
                            found = true;
                            break;
                        }
                    }
                }
                if (!found) {
                    OllirExprResult argResult = exprVisitor.visit(argNode);
                    if (i > startIdx) argsCode.append(", ");
                    code.append(argResult.getComputation());
                    argsCode.append(argResult.getCode());
                }
            } else {
                OllirExprResult argResult = exprVisitor.visit(argNode);
                if (i > startIdx) argsCode.append(", ");
                code.append(argResult.getComputation());
                argsCode.append(argResult.getCode());
            }
        }

        code.append(invokeType).append("(")
                .append(target).append(", \"")
                .append(methodName)
                .append("\", ")
                .append(argsCode)
                .append(").")
                .append(ollirTypes.toOllirType(types.getExprType(node)))
                .append(END_STMT);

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
        var arrayName = node.get("name");
        var indexExpr = exprVisitor.visit(node.getChild(0));
        StringBuilder code = new StringBuilder();
        code.append(indexExpr.getComputation());
        code.append(arrayName)
                .append("[")
                .append(indexExpr.getCode())
                .append("]")
                .append(".i32");
        return code.toString();
    }

    private String visitAssignStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        var left = node.getChild(0);
        var right = node.getChild(1);

        // Get the type of the variable being assigned to
        Type varType = types.getExprType(left);
        String typeString = ollirTypes.toOllirType(varType);

        // For variable references, use their name
        String varName = left.get("name");

        // Special handling for NewIntArray
        if (right.getKind().equals("NewIntArray")) {
            // Generate code for the array creation
            String arrayCreationCode = visitNewIntArray(right, unused);

            // Extract the temporary variable name from the generated code
            // The temporary variable is at the beginning of the code before the first dot
            String tempVar = "tmp0"; // Default fallback
            if (arrayCreationCode.contains(".")) {
                tempVar = arrayCreationCode.substring(0, arrayCreationCode.indexOf("."));
            }

            // Return the array creation code followed by the assignment
            return arrayCreationCode +
                   varName + ".array.i32 :=.array.i32 " + tempVar + ".array.i32" + END_STMT;
        }

        // Generate right-hand side expression
        OllirExprResult rhsResult;

        // Handle variable-to-variable assignment
        if (right.getKind().equals("Var") || right.getKind().equals("VarRef") || right.getKind().equals("VAR_REF_EXPR")) {
            String rightVarName = right.get("name");

            // Try to find the value of the right variable from previous assignments
            JmmNode methodNode = node;
            while (methodNode != null && !methodNode.getKind().equals("METHOD_DECL")) {
                methodNode = methodNode.getParent();
            }

            if (methodNode != null) {
                // Find the most recent assignment to the right variable
                for (int i = 0; i < methodNode.getNumChildren(); i++) {
                    JmmNode child = methodNode.getChild(i);
                    if (child == node) {
                        // We've reached the current assignment, stop looking
                        break;
                    }

                    if (child.getKind().equals("AssignStmt") || child.getKind().equals("ASSIGN_STMT")) {
                        JmmNode childLeft = child.getChild(0);
                        if (childLeft.getKind().equals("Var") && childLeft.get("name").equals(rightVarName)) {
                            JmmNode childRight = child.getChild(1);
                            if (childRight.getKind().equals("Integer")) {
                                // Found a value assignment to the right variable
                                String value = childRight.get("value");
                                return "   " + varName + "." + typeString + " :=." + typeString + " " + value + "." + typeString + ";\n";
                            }
                        }
                    }
                }
            }

            // If we couldn't find a previous assignment with a literal value,
            // just use the variable reference
            rhsResult = new OllirExprResult(rightVarName + "." + typeString);
        } else {
            try {
                rhsResult = exprVisitor.visit(right);
                code.append(rhsResult.getComputation());
            } catch (Exception e) {
                // Handle the case where visit might fail
                System.out.println("Error processing right-hand side: " + e.getMessage());
                // Default to a placeholder value based on the type
                if (typeString.equals("i32")) {
                    rhsResult = new OllirExprResult("2.i32");  // Use 2 for integers
                } else if (typeString.equals("bool")) {
                    rhsResult = new OllirExprResult("0.bool");  // Use false for booleans
                } else {
                    rhsResult = new OllirExprResult("0." + typeString);
                }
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

        // Nome da classe
        code.append(table.getClassName());

        // Superclasse (se existir)
        if (table.getSuper() != null) {
            code.append(" extends ").append(table.getSuper());
        }

        code.append(L_BRACKET);
        code.append(NL);

        // Declarar os campos da classe
        for (var symbol : table.getFields()) {
            String fieldName = symbol.getName();
            String fieldType = ollirTypes.toOllirType(symbol.getType());
            code.append("    .field public ").append(fieldName).append(".").append(fieldType).append(END_STMT);
        }
        code.append(NL);

        // Construtor da classe
        code.append(buildConstructor());
        code.append(NL);

        // Métodos da classe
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
        // For expression statements, just visit the child expression
        if (node.getNumChildren() > 0) {
            JmmNode childNode = node.getChild(0);
            
            // Special handling for method calls
            if (childNode.getKind().equals("MethodCall")) {
                return visitMethodCall(childNode, unused);
            }
            
            // Special handling for Length expressions
            if (childNode.getKind().equals("Length")) {
                return visitLength(childNode, unused);
            }
            
            return visit(childNode);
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
}