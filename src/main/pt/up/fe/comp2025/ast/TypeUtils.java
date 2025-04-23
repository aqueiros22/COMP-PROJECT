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
        } else if (expr.getKind().equals("Var") || expr.getKind().equals("VarRef") || expr.getKind().equals("VAR_REF_EXPR")) {
            // Handle variable references by looking up their type in the symbol table
            String varName = expr.get("name");
            
            // Check current method's local variables and parameters
            String currentMethod = getCurrentMethod(expr);
            if (currentMethod != null) {
                // Check parameters
                for (var param : table.getParameters(currentMethod)) {
                    if (param.getName().equals(varName)) {
                        return param.getType();
                    }
                }
                
                // Check local variables
                for (var local : table.getLocalVariables(currentMethod)) {
                    if (local.getName().equals(varName)) {
                        return local.getType();
                    }
                }
            }
            
            // Check fields
            for (var field : table.getFields()) {
                if (field.getName().equals(varName)) {
                    return field.getType();
                }
            }
            
            // Default to int if we can't determine the type
            return newIntType();
        }
        // Default case (should be updated as needed)
        return newVoidType();
    }
    
    /**
     * Helper method to find the current method containing this node
     */
    private String getCurrentMethod(JmmNode node) {
        JmmNode current = node;
        while (current != null) {
            if (current.getKind().equals("METHOD_DECL")) {
                return current.get("name");
            }
            current = current.getParent();
        }
        return null;
    }

    public boolean isArray(JmmNode expr) {
        return expr.hasAttribute("isArray") && Boolean.parseBoolean(expr.get("isArray"));
    }
}
