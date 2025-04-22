package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.ast.Kind;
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

    private final TypeUtils types;
    private final OptUtils ollirTypes;


    private final OllirExprGeneratorVisitor exprVisitor;
    private String currentMethodName;

    public OllirGeneratorVisitor(SymbolTable table) {
        this.table = table;
        this.types = new TypeUtils(table);
        this.ollirTypes = new OptUtils(types);
        exprVisitor = new OllirExprGeneratorVisitor(table);
    }


    @Override
    protected void buildVisitor() {

        addVisit(PROGRAM, this::visitProgram);
        addVisit(CLASS_DECL, this::visitClass);
        addVisit(METHOD_DECL, this::visitMethodDecl);
        addVisit(PARAM, this::visitParam);
        addVisit(RETURN_STMT, this::visitReturn);
        addVisit(ASSIGN_STMT, this::visitAssignStmt);
        addVisit(VAR_DECL, this::visitVarDecl);
        addVisit(BINARY_EXPR, this::visitBinaryOp);
        addVisit(IF, this::visitIfStmt);
        addVisit(WHILE, this::visitWhileStmt);
        addVisit(METHOD_CALL, this::visitMethodCall);
        addVisit(ARRAY_ACCESS, this::visitArrayAccess);
        addVisit(ARRAY, this::visitArrayDecl);
        addVisit(BOOLEAN_LITERAL, this::visitLiteral);
        addVisit(INTEGER_LITERAL, this::visitLiteral);
        addVisit(VAR_REF_EXPR, this::visitLiteral);
        addVisit(IMPORT_DECL, this::visitImportDecl);
        addVisit(PARAM, this::visitParam);
        addVisit(TYPE, this::visitType);

//        setDefaultVisit(this::defaultVisit);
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
        currentMethodName = node.get("name");
        StringBuilder code = new StringBuilder(".method ");

        boolean isStatic = node.getBoolean("isStatic", false);
        boolean isPublic = node.getBoolean("isPublic", false);
        String name = node.get("name");
        
        // Special case for main method - use "public static" order
        if (name.equals("main") && isStatic && isPublic) {
            code.append("public static ");
        } else {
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

        code.append("}").append(NL);

        return code.toString();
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
        StringBuilder code = new StringBuilder("ret");
        if (node.getNumChildren() > 0) {
            var exprResult = exprVisitor.visit(node.getChild(0));
            Type exprType = types.getExprType(node.getChild(0));
            code.append(".").append(ollirTypes.toOllirType(exprType).replace(".", ""));
            code.append(SPACE).append(exprResult.getCode());
            code.append(END_STMT);
            return code.toString();
        } else {
            // Obter o nó da declaração do método ancestral
            JmmNode methodNode = node;
            if (methodNode != null) {
                // Obter o tipo de retorno declarado
                JmmNode returnTypeNode = methodNode.getChildren(TYPE).getFirst();
                Type declaredReturnType = TypeUtils.convertType(returnTypeNode);

                // Se o tipo de retorno declarado for void, usar ret.V
                if (declaredReturnType.getName().equals("void")) {
                    code.append(".V").append(END_STMT);
                } else {
                    // Caso contrário, mesmo sem valor de retorno, precisamos de um tipo.
                    // Isto pode indicar um erro no código fonte.
                    // Poderias gerar um erro ou retornar um valor padrão (e.g., 0 para int, false para boolean).
                    // Para agora, vamos manter .V como um fallback, mas idealmente isto seria um erro.
                    code.append(".V").append(END_STMT);
                }
            } else {
                // Se não encontrarmos o nó do método, usar .V como fallback
                code.append(".V").append(END_STMT);
            }
            return code.toString();
        }
    }
    private String visitBinaryOp(JmmNode node, Void unused) {
        var left = exprVisitor.visit(node.getChild(0));
        var right = exprVisitor.visit(node.getChild(1));
        var operator = node.get("op");
        StringBuilder code = new StringBuilder();
        code.append(left.getComputation());
        code.append(right.getComputation());
        var resultType = types.getExprType(node);
        code.append(left.getCode())
                .append(SPACE)
                .append(operator)
                .append(ollirTypes.toOllirType(resultType))
                .append(SPACE)
                .append(right.getCode())
                .append(END_STMT);
        return code.toString();
    }
    private String visitIfStmt(JmmNode node, Void unused) {
        var condition = exprVisitor.visit(node.getChild(0));
        StringBuilder code = new StringBuilder();
        code.append(condition.getComputation());
        code.append("if (")
                .append(condition.getCode())
                .append(") ")
                .append(L_BRACKET);
        var ifBody = node.getChildren("IF").stream()
                .map(this::visit)
                .collect(Collectors.joining("\n   ", "   ", ""));
        code.append(ifBody);
        code.append(R_BRACKET);
        return code.toString();
    }
    private String visitWhileStmt(JmmNode node, Void unused) {
        var condition = exprVisitor.visit(node.getChild(0));
        StringBuilder code = new StringBuilder();
        code.append(condition.getComputation());
        code.append("while (")
                .append(condition.getCode())
                .append(") ")
                .append(L_BRACKET);
        var body = node.getChildren("BODY").stream()
                .map(this::visit)
                .collect(Collectors.joining("\n   ", "   ", ""));
        code.append(body);
        code.append(R_BRACKET);
        return code.toString();
    }
    private String visitMethodCall(JmmNode node, Void unused) {
        var methodName = node.get("methodName");
        var args = node.getChildren("ARG").stream()
                .map(exprVisitor::visit)
                .map(OllirExprResult::getCode)
                .collect(Collectors.joining(", "));
        StringBuilder code = new StringBuilder();
        code.append("invokevirtual(")
                .append("this, \"")
                .append(methodName)
                .append("\", ")
                .append(args)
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

        Type varType = types.getExprType(left);
        String typeString = ollirTypes.toOllirType(varType);
        String varName = left.get("name");

        OllirExprResult rhsResult = exprVisitor.visit(right);
        code.append(rhsResult.getComputation());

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

    private String defaultVisit(JmmNode node, Void unused) {
        System.out.println("Unhandled node: " + node);
        return "";
    }
}