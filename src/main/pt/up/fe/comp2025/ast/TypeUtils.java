package pt.up.fe.comp2025.ast;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.symboltable.JmmSymbolTable;

import java.util.Optional;

/**
 * Utility methods regarding types.
 */
public class TypeUtils {


    private final JmmSymbolTable table;

    public TypeUtils(SymbolTable table) {
        this.table = (JmmSymbolTable) table;
    }

    public static Type newIntType() {
        return new Type("int", false);
    }

    public static Type newVoidType() {
        return new Type("void", false);
    }
    public static Type newBooleanType() {
        return new Type("boolean", false);
    }

    public static Type convertType(JmmNode typeNode) {
        var name = typeNode.get("name");
        var isArray = typeNode.hasAttribute("isArray") && Boolean.parseBoolean(typeNode.get("isArray"));
        return new Type(name, isArray);
    }

    /**
     * Gets the {@link Type} of an arbitrary expression.
     *
     * @param expr
     * @return Type of the expression
     */
    public Type getExprType(JmmNode expr) {
        System.out.println("Expr kind: " + expr.getKind());
        switch (expr.getKind()) {
            case "INTEGER_LITERAL":
                return newIntType();

            case "BOOLEAN_LITERAL":
                return newBooleanType();

            case "METHOD_CALL":
                String methodName = expr.get("name");
                return table.getReturnType(methodName);

            case "VAR_REF_EXPR":
            case "Var": {
                String varName = expr.get("name");
                Optional<JmmNode> maybeMethodNode = expr.getAncestor("MethodDecl");

                if (maybeMethodNode.isPresent()) {
                    String currentMethod = maybeMethodNode.get().get("name");
                    System.out.println("Current method: " + currentMethod);

                    for (var local : table.getLocalVariables(currentMethod)) {
                        if (local.getName().equals(varName)) {
                            return local.getType();
                        }
                    }

                    for (var param : table.getParameters(currentMethod)) {
                        if (param.getName().equals(varName)) {
                            return param.getType();
                        }
                    }
                } else {
                    System.out.println("Método ancestral não encontrado para: " + varName);
                }

                // Fora do if: campos da classe (variáveis de instância)
                for (var field : table.getFields()) {
                    if (field.getName().equals(varName)) {
                        return field.getType();
                    }
                }

                System.out.println("⚠️ Variável não encontrada: " + varName);
                break; // para não cair no return final
            }
            // não encontrou a variável

            case "NEW_INT_ARRAY":
                return new Type("int", true);

            case "NEW_OBJECT":
                return new Type(expr.get("name"), false);

            case "THIS":
                return new Type(table.getClassName(), false);


            default:
                if (expr.hasAttribute("type")) {
                    return convertType(expr.getChild(0));
                }
        }

        return newVoidType(); // fallback para erros
    }


    public boolean isArray(JmmNode expr) {
        return expr.hasAttribute("isArray") && Boolean.parseBoolean(expr.get("isArray"));
    }
}
