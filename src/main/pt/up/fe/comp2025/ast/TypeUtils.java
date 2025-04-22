package pt.up.fe.comp2025.ast;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.symboltable.JmmSymbolTable;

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
        if (expr.getKind().equals("IntLiteral") ||
                expr.getKind().equals("INTEGER_LITERAL") ||
                expr.getKind().equals("Integer")) {
            return newIntType();
        } else if (expr.getKind().equals("MethodCall")) {
            String methodName = expr.get("name");
            return table.getReturnType(methodName);
        } else if (expr.hasAttribute("type")) {
            return convertType(expr.getChild(0));
        } else if ((expr.getKind().equals("VAR_REF_EXPR")) || (expr.getKind().equals("VAR")))   {
            String varName = expr.get("name");
            for (var local : table.getLocalVariables(table.getMethods().getFirst())
            ) {
                if (local.getName().equals(varName)) {
                    return local.getType();
                }
            }
            for (var param : table.getParameters(table.getMethods().getFirst())) {
                if (param.getName().equals(varName)) {
                    return param.getType();
                }
            }
            for (var field : table.getFields()) {
                if (field.getName().equals(varName)) {
                    return field.getType();
                }
            }
        } else if (expr.getKind().equals("Array")) {
            return new Type("array", true);
        }
        // Default case (should be updated as needed)
        return newVoidType();
    }
    public boolean isArray(JmmNode expr) {
        return expr.hasAttribute("isArray") && Boolean.parseBoolean(expr.get("isArray"));
    }
}
