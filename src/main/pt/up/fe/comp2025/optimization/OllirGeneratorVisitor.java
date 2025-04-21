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
        // Lógica para processar o nó do tipo Type
        var typeName = node.get("name"); // Exemplo: obtém o nome do tipo
        return typeName; // Retorna o nome do tipo como string
    }
   
    private String visitImportDecl(JmmNode node, Void unused) {
        // Extrai o nome completo do import (geralmente armazenado como um atributo ou filhos do nó)
        StringBuilder importName = new StringBuilder();
        for (JmmNode child : node.getChildren()) {
            if (importName.length() > 0) {
                importName.append(".");
            }
            importName.append(child.get("value")); // Assume que o valor do nó contém o nome do identificador
        }
        // Retorna o nome completo do import como uma string
        return importName.toString();
    }
    private String visitMethodDecl(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder(".method ");
    
        // Check if the method is public
        boolean isPublic = node.getBoolean("isPublic", false);
        if (isPublic) {
            code.append("public ");
        }
    
        // Add method name
        var name = node.get("name"); // Certifique-se de que o nome está correto na AST
        code.append(name);
    
        // Add parameters
        var paramsCode = node.getChildren(PARAM).stream()
                .map(this::visit)
                .collect(Collectors.joining(", "));
        code.append("(").append(paramsCode).append(")");
    
        // Determine return type dynamically
        var returnTypeNode = node.getChild(0); // Certifique-se de que o tipo de retorno está correto na AST
        String returnType = visit(returnTypeNode);
        code.append(" : ").append(returnType);
    
        // Open method body
        code.append(" {").append(NL);
    
        // Add local variable declarations
        var localVars = node.getChildren(VAR_DECL).stream()
                .map(this::visit)
                .collect(Collectors.joining(NL + "   ", "   ", ""));
        code.append(localVars).append(NL);
    
        // Add method body (statements)
        var stmtsCode = node.getChildren(STMT).stream()
                .map(this::visit)
                .collect(Collectors.joining(NL + "   ", "   ", ""));
        code.append(stmtsCode);
    
        // Add return statement if present
        var returnStmt = node.getChildren(RETURN_STMT).stream()
                .map(this::visit)
                .findFirst()
                .orElse("");
        code.append(returnStmt);
    
        // Close method body
        code.append(NL).append("}").append(NL);
    
        return code.toString();
    }
    
    private String visitVarDecl(JmmNode node, Void unused) {
        // Get the type and name of the variable
        var typeCode = ollirTypes.toOllirType(types.getExprType(node));
        var varName = node.get("name");
    
        // Generate code for the declaration
        return varName + "." + typeCode + END_STMT;
    }
    
    private String visitReturn(JmmNode node, Void unused) {
        // Determine the return type dynamically
        Type retType = types.getExprType(node);
    
        StringBuilder code = new StringBuilder();
    
        // Visit the return expression if it exists
        var expr = node.getNumChildren() > 0 ? exprVisitor.visit(node.getChild(0)) : OllirExprResult.EMPTY;
    
        // Append computation code for the expression
        code.append(expr.getComputation());
    
        // Generate the return statement
        code.append("ret");
        code.append(ollirTypes.toOllirType(retType));
        code.append(SPACE);
    
        // Append the return value code
        code.append(expr.getCode());
    
        code.append(END_STMT);
    
        return code.toString();
    }
    private String visitBinaryOp(JmmNode node, Void unused) {
        // Obter os operandos esquerdo e direito
        var left = exprVisitor.visit(node.getChild(0));
        var right = exprVisitor.visit(node.getChild(1));
    
        // Obter o operador
        var operator = node.get("op"); // Exemplo: "+", "-", "*", "/"
    
        // Gerar código para os operandos
        StringBuilder code = new StringBuilder();
        code.append(left.getComputation());
        code.append(right.getComputation());
    
        // Gerar código para a operação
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
        // Obter a condição
        var condition = exprVisitor.visit(node.getChild(0));
    
        // Gerar código para a condição
        StringBuilder code = new StringBuilder();
        code.append(condition.getComputation());
    
        // Gerar código para o corpo do "if"
        code.append("if (")
            .append(condition.getCode())
            .append(") ")
            .append(L_BRACKET);
    
        var ifBody = node.getChildren("IF_BODY").stream()
            .map(this::visit)
            .collect(Collectors.joining("\n   ", "   ", ""));
        code.append(ifBody);
        code.append(R_BRACKET);
    
    
        return code.toString();
    }
    private String visitWhileStmt(JmmNode node, Void unused) {
        // Obter a condição
        var condition = exprVisitor.visit(node.getChild(0));
    
        // Gerar código para a condição
        StringBuilder code = new StringBuilder();
        code.append(condition.getComputation());
    
        // Gerar código para o corpo do "while"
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
        // Obter o nome do método e os argumentos
        var methodName = node.get("methodName");
        var args = node.getChildren("ARG").stream()
            .map(exprVisitor::visit)
            .map(OllirExprResult::getCode)
            .collect(Collectors.joining(", "));
    
        // Gerar código para a chamada do método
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
        // Obter o valor do literal
        var value = node.get("value");
    
        // Gerar código para o literal
        return value;
    }
    private String visitArrayDecl(JmmNode node, Void unused) {
        // Obter o nome e o tamanho do array
        var arrayName = node.get("name");
        var sizeExpr = exprVisitor.visit(node.getChild(0));
    
        // Gerar código para o tamanho do array
        StringBuilder code = new StringBuilder();
        code.append(sizeExpr.getComputation());
    
        // Gerar código para a declaração do array
        code.append(arrayName)
            .append(".array.i32 :=.array.i32 new(array, ")
            .append(sizeExpr.getCode())
            .append(").array.i32")
            .append(END_STMT);
    
        return code.toString();
    }
    private String visitArrayAccess(JmmNode node, Void unused) {
        // Obter o nome do array e o índice
        var arrayName = node.get("name");
        var indexExpr = exprVisitor.visit(node.getChild(0));
    
        // Gerar código para o índice
        StringBuilder code = new StringBuilder();
        code.append(indexExpr.getComputation());
    
        // Gerar código para o acesso ao array
        code.append(arrayName)
            .append("[")
            .append(indexExpr.getCode())
            .append("]")
            .append(".i32");
    
        return code.toString();
    }

    private String visitAssignStmt(JmmNode node, Void unused) {

        var rhs = exprVisitor.visit(node.getChild(1));

        StringBuilder code = new StringBuilder();

        // code to compute the children
        code.append(rhs.getComputation());

        // code to compute self
        // statement has type of lhs
        var left = node.getChild(0);
        Type thisType = types.getExprType(left);
        String typeString = ollirTypes.toOllirType(thisType);
        var varCode = left.get("name") + typeString;


        code.append(varCode);
        code.append(SPACE);

        code.append(ASSIGN);
        code.append(typeString);
        code.append(SPACE);

        code.append(rhs.getCode());

        code.append(END_STMT);

        return code.toString();
    }


    

    private String visitParam(JmmNode node, Void unused) {

        var typeCode = ollirTypes.toOllirType(node.getChild(0));
        var id = node.get("name");

        String code = id + typeCode;

        return code;
    }


    


    private String visitClass(JmmNode node, Void unused) {
        System.out.println("Visiting CLASS_DECL node: " + node);
        StringBuilder code = new StringBuilder();

        code.append(NL);
        code.append(table.getClassName());
        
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
    
        // Process all children of the program node
        node.getChildren().stream()
                .map(this::visit)
                .forEach(code::append);
    
        return code.toString();
    }

    /**
     * Default visitor. Visits every child node and return an empty string.
     *
     * @param node
     * @param unused
     * @return
     */
    private String defaultVisit(JmmNode node, Void unused) {
        System.out.println("Unhandled node: " + node);
        return "";
    }
}
