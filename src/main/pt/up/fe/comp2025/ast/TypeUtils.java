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
        
        // Check for array indicators
        var isArray = false;
        
        // Method 1: Check isArray attribute
        if (typeNode.hasAttribute("isArray")) {
            String isArrayStr = typeNode.get("isArray");
            isArray = Boolean.parseBoolean(isArrayStr);
        }
        
        // Method 2: Check for varargs (which are arrays)
        if (typeNode.hasAttribute("isVarargs")) {
            String isVarargsStr = typeNode.get("isVarargs");
            if (Boolean.parseBoolean(isVarargsStr)) {
                isArray = true;
            }
        }
        
        return new Type(name, isArray);
    }

    /**
     * Gets the {@link Type} of an arbitrary expression.
     *
     * @param expr
     * @return Type of the expression
     */
    public Type getExprType(JmmNode expr) {
        String kind = expr.getKind();
        
        if (kind.equals("IntLiteral") ||
                kind.equals("INTEGER_LITERAL") ||
                kind.equals("Integer")) {
            return newIntType();
        } else if (kind.equals("BooleanLiteral") || 
                  kind.equals("BOOLEAN_LITERAL") ||
                  kind.equals("Boolean") || 
                  kind.equals("True") || 
                  kind.equals("False")) {
            return new Type("boolean", false);
        } else if (kind.equals("MethodCall") || kind.equals("METHOD_CALL")) {
            String methodName = expr.get("name");
            return table.getReturnType(methodName);
        } else if (expr.hasAttribute("type")) {
            return convertType(expr.getChild(0));
        } else if (kind.equals("Var") || kind.equals("VarRef") || kind.equals("VAR_REF_EXPR")) {
            // Handle variable references by looking up their type in the symbol table
            String varName = expr.get("name");
            
            // Special case for boolean literals
            if (varName.equals("true") || varName.equals("false")) {
                return new Type("boolean", false);
            }
            
            // Check current method's local variables and parameters
            String currentMethod = getCurrentMethod(expr);
            if (currentMethod != null) {
                // Check parameters - including special handling for varargs
                for (var param : table.getParameters(currentMethod)) {
                    if (param.getName().equals(varName)) {
                        Type paramType = param.getType();
                        
                        // Special case: if this is a varargs parameter, make sure it's treated as an array
                        if (isVarargsParameter(expr, varName, currentMethod)) {
                            // Ensure varargs parameters are always treated as arrays
                            return new Type(paramType.getName(), true);
                        }
                        
                        return paramType;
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
        } else if (kind.equals("ArrayAccess") || kind.equals("ARRAY_ACCESS")) {
            JmmNode array = expr.getChild(0);
            Type arrayType = getExprType(array);

            if (arrayType != null && arrayType.isArray()) {
                return new Type(arrayType.getName(), false);
            }

            return null;
        } else if (kind.equals("Length") || kind.equals("LENGTH")) {
            // .length always returns int
            return newIntType();
        } else if (kind.equals("NewIntArray") || kind.equals("NEW_INT_ARRAY")) {
            return new Type("int", true);
        } else if (kind.equals("NewObject") || kind.equals("NEW_OBJECT")) {
            String className = expr.get("name");
            return new Type(className, false);
        } else if (kind.equals("This") || kind.equals("THIS")) {
            return new Type(table.getClassName(), false);
        } else if (kind.equals("Array") || kind.equals("ARRAY")) {
            // Array literal - infer type from first element if available
            if (expr.getNumChildren() > 0) {
                Type elementType = getExprType(expr.getChild(0));
                if (elementType != null) {
                    return new Type(elementType.getName(), true);
                }
            }
            // Default to int array if we can't determine
            return new Type("int", true);
        } else if (kind.equals("BinaryExpr") || kind.equals("BINARY_EXPR")) {
            // Handle binary expressions
            String op = expr.hasAttribute("op") ? expr.get("op") : "+";
            
            if (op.equals("<") || op.equals("<=") || op.equals(">") || 
                op.equals(">=") || op.equals("&&") || op.equals("||")) {
                return new Type("boolean", false);
            } else {
                return newIntType();
            }
        } else if (kind.equals("Paren")) {
            return getExprType(expr.getChild(0));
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

    /**
     * Checks if a variable is a varargs parameter by looking at the AST structure
     */
    private boolean isVarargsParameter(JmmNode expr, String varName, String methodName) {
        // Find the method declaration node
        JmmNode current = expr;
        while (current != null && !current.getKind().equals("METHOD_DECL")) {
            current = current.getParent();
        }
        
        if (current == null) {
            return false;
        }
        
        // Look through the parameters of this method
        for (JmmNode child : current.getChildren()) {
            if (child.getKind().equals("Param") || child.getKind().equals(Kind.PARAM.toString())) {
                if (child.get("name").equals(varName)) {
                    // Check if this parameter has isVarargs=true in its type
                    for (JmmNode typeChild : child.getChildren()) {
                        if (typeChild.getKind().equals("Type") || typeChild.getKind().equals(Kind.TYPE.toString())) {
                            return typeChild.hasAttribute("isVarargs") && 
                                   Boolean.parseBoolean(typeChild.get("isVarargs"));
                        }
                    }
                }
            }
        }
        
        return false;
    }
}
