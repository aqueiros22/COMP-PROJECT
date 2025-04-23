package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.comp2025.ast.TypeUtils;
import pt.up.fe.comp2025.symboltable.JmmSymbolTable;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Checks type compatibility in expressions, assignments, and method calls.
 */
public class TypeCheckingVisitor extends AnalysisVisitor {

    private String currentMethod;
    private TypeUtils typeUtils;

    public TypeCheckingVisitor() {
        this.typeUtils = null; // Will be initialized in analyze method
    }

    @Override
    public List<Report> analyze(JmmNode root, SymbolTable table) {
        this.typeUtils = new TypeUtils(table);
        return super.analyze(root, table);
    }

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.ASSIGN_STMT, this::visitAssignStmt);
        addVisit(Kind.BINARY_EXPR, this::visitBinaryExpr);
        addVisit(Kind.RETURN_STMT, this::visitReturnStmt);
        addVisit(Kind.IF, this::visitIfStmt);
        addVisit(Kind.WHILE, this::visitWhileStmt);
        addVisit(Kind.ARRAY_ACCESS, this::visitArrayAccess);
        addVisit(Kind.METHOD_CALL, this::visitMethodCall);

    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        currentMethod = method.get("name");
        return null;
    }


    private Void visitAssignStmt(JmmNode assignStmt, SymbolTable table) {
        JmmNode lhs = assignStmt.getChild(0);
        JmmNode rhs = assignStmt.getChild(1);

        Type lhsType = getNodeType(lhs, table);
        Type rhsType = getNodeType(rhs, table);
        System.out.println("LHS TYPE: " + lhsType + " | RHS TYPE: " + rhsType);
        
        // Debug imports
        System.out.println("Imports raw: " + table.getImports());
        for (String imp : table.getImports()) {
            System.out.println("Import: '" + imp + "' | Class: " + imp.getClass().getName());
        }

        if (lhsType == null || rhsType == null) {
            return null; // Error already reported
        }

        // Check if both types are imported
        boolean lhsIsImported = isTypeImported(lhsType.getName(), table);
        boolean rhsIsImported = isTypeImported(rhsType.getName(), table);
        System.out.println("LHS TYPE NAME: '" + lhsType.getName() + "' | RHS TYPE NAME: '" + rhsType.getName() + "'");
        System.out.println("LHS IS IMPORTED: " + lhsIsImported + " | RHS IS IMPORTED: " + rhsIsImported);

        if (lhsIsImported && rhsIsImported) {
            System.out.println("Both are imports, assuming assignment is valid.");
            // Skip strict type checking for imported types
            return null;
        } else if (!areTypesCompatible(lhsType, rhsType, table)) {
            addReport(newError(assignStmt,
                    "Type mismatch in assignment: cannot assign " +
                            typeToString(rhsType) + " to " + typeToString(lhsType)));
        }
        System.out.println("Reached end of visitAssignStmt");

        return null;
    }

    // Helper method to check if a type is imported
    private boolean isTypeImported(String typeName, SymbolTable table) {
        System.out.println("Checking if type '" + typeName + "' is imported");
        for (String importName : table.getImports()) {
            System.out.println("  Comparing with import: '" + importName + "'");
            
            // Direct match
            if (importName.equals(typeName)) {
                System.out.println("  Direct match found!");
                return true;
            }
            
            // Check if import is a list (like [A])
            if (importName.startsWith("[") && importName.endsWith("]")) {
                String cleanImport = importName.substring(1, importName.length() - 1);
                System.out.println("  Cleaned import: '" + cleanImport + "'");
                if (cleanImport.equals(typeName)) {
                    System.out.println("  Match found after cleaning brackets!");
                    return true;
                }
            }
            
            // Handle fully qualified imports
            if (importName.contains(".")) {
                String[] parts = importName.split("\\.");
                String simpleName = parts[parts.length - 1];
                System.out.println("  Simple name from qualified: '" + simpleName + "'");
                if (simpleName.equals(typeName)) {
                    System.out.println("  Match found in qualified name!");
                    return true;
                }
            }
        }
        System.out.println("  No match found for '" + typeName + "'");
        return false;
    }

    private Void visitBinaryExpr(JmmNode binaryExpr, SymbolTable table) {
        JmmNode left = binaryExpr.getChild(0);
        JmmNode right = binaryExpr.getChild(1);
        
        Type leftType = getNodeType(left, table);
        Type rightType = getNodeType(right, table);

        System.out.println("LEFT TYPE: " + leftType + " | RIGHT TYPE: " + rightType);
        System.out.println("LEFT KIND: " + left.getKind() + " | RIGHT KIND: " + right.getKind());


        if (leftType == null || rightType == null) {
            return null; // Error already reported
        }
        
        String operator = binaryExpr.hasAttribute("op") ? binaryExpr.get("op") : "*";
        
        // For arithmetic operations (+, -, *, /), both operands must be numeric
        if (operator.equals("+") || operator.equals("-") || 
            operator.equals("*") || operator.equals("/")) {
            
            // If either operand is boolean, report error for arithmetic operations
            if (isBooleanType(leftType) || isBooleanType(rightType)) {
                addReport(newError(binaryExpr, 
                    "Operator '" + operator + "' cannot be applied to " + 
                    typeToString(leftType) + ", " + typeToString(rightType)));
                return null;
            }
            
            // If either operand is not numeric, report error
            if (!isNumericType(leftType) || !isNumericType(rightType)) {
                addReport(newError(binaryExpr, 
                    "Operator '" + operator + "' cannot be applied to " + 
                    typeToString(leftType) + ", " + typeToString(rightType)));
            }
        }
        // For arithmetic operations (+, -, *, /), both operands must be numeric
        if (operator.equals("+") || operator.equals("-") ||
                operator.equals("*") || operator.equals("/")) {

            if (!isNumericType(leftType) || !isNumericType(rightType)) {
                addReport(newError(binaryExpr,
                        "Operator '" + operator + "' cannot be applied to " +
                                typeToString(leftType) + ", " + typeToString(rightType)));
            }
        }

        // For logical operations, both operands must be boolean
        if (operator.equals("&&")) {
            if (!isBooleanType(leftType) || !isBooleanType(rightType)) {
                addReport(newError(binaryExpr, 
                    "Operator '&&' cannot be applied to " + 
                    typeToString(leftType) + ", " + typeToString(rightType)));
            }
        }
        
        // For comparison operations, both operands must be numeric
        if (operator.equals("<") || operator.equals("<=") || 
            operator.equals(">") || operator.equals(">=")) {
            if (!isNumericType(leftType) || !isNumericType(rightType)) {
                addReport(newError(binaryExpr, 
                    "Operator '" + operator + "' cannot be applied to " + 
                    typeToString(leftType) + ", " + typeToString(rightType)));
            }
        }
        
        return null;
    }

    private Void visitReturnStmt(JmmNode returnStmt, SymbolTable table) {
        if (returnStmt.getNumChildren() == 0) {
            return null; // void return
        }
        
        JmmNode expr = returnStmt.getChild(0);
        Type exprType = getNodeType(expr, table);
        Type methodReturnType = table.getReturnType(currentMethod);
        
        if (exprType == null) {
            return null; // Error already reported
        }
        
        if (!areTypesCompatible(methodReturnType, exprType, table)) {
            addReport(newError(returnStmt, 
                "Incompatible return type: cannot convert from " + 
                typeToString(exprType) + " to " + typeToString(methodReturnType)));
        }
        
        return null;
    }

    private Void visitIfStmt(JmmNode ifStmt, SymbolTable table) {
        JmmNode condition = ifStmt.getChild(0);
        Type conditionType = getNodeType(condition, table);
        
        if (conditionType == null) {
            return null; // Error already reported
        }
        
        if (!isBooleanType(conditionType)) {
            addReport(newError(ifStmt, 
                "Type mismatch: cannot convert from " + 
                typeToString(conditionType) + " to boolean"));
        }
        
        return null;
    }

    private Void visitWhileStmt(JmmNode whileStmt, SymbolTable table) {
        JmmNode condition = whileStmt.getChild(0);
        Type conditionType = getNodeType(condition, table);
        
        if (conditionType == null) {
            return null; // Error already reported
        }
        
        if (!isBooleanType(conditionType)) {
            addReport(newError(whileStmt, 
                "Type mismatch: cannot convert from " + 
                typeToString(conditionType) + " to boolean"));
        }
        
        return null;
    }

    private Void visitArrayAccess(JmmNode arrayAccess, SymbolTable table) {
        JmmNode array = arrayAccess.getChild(0);
        JmmNode index = arrayAccess.getChild(1);
        
        Type arrayType = getNodeType(array, table);
        Type indexType = getNodeType(index, table);
        
        if (arrayType == null || indexType == null) {
            return null; // Error already reported
        }
        
        if (!arrayType.isArray()) {
            addReport(newError(arrayAccess, 
                "Type " + typeToString(arrayType) + " does not have a valid length"));
        }
        
        if (!isNumericType(indexType)) {
            addReport(newError(arrayAccess, 
                "Array index must be an integer"));
        }
        
        return null;
    }

    private Void visitMethodCall(JmmNode methodCall, SymbolTable table) {
        JmmNode object = methodCall.getChild(0);
        String methodName = methodCall.get("name");

        Type objectType = getNodeType(object, table);

        if (objectType == null) {
            return null; // Error already reported
        }

        // If it's a call on this class
        if (objectType.getName().equals(table.getClassName())) {
            // Check if method exists
            if (!table.getMethods().contains(methodName)) {
                // Check if it might be in the superclass
                if (table.getSuper() == null) {
                    addReport(newError(methodCall,
                            "Method " + methodName + " not found in class " + table.getClassName()));
                }
            } else {
                List<Symbol> parameters = table.getParameters(methodName);
                int paramCount = methodCall.getNumChildren() - 1; // Subtract the object reference

                // Check if the last parameter is a varargs parameter
                boolean isVarargs = !parameters.isEmpty() &&
                        parameters.get(parameters.size() - 1).getType().isArray();

                if (isVarargs) {
                    int fixedParams = parameters.size() - 1;

                    // Validation of fixed arguments
                    for (int i = 0; i < fixedParams && i < paramCount; i++) {
                        Type paramType = parameters.get(i).getType();
                        Type argType = getNodeType(methodCall.getChild(i + 1), table);

                        if (argType == null) continue; // Error already reported

                        if (!areTypesCompatible(paramType, argType, table)) {
                            addReport(newError(methodCall,
                                    "Incompatible types for argument " + (i + 1) + " of method " +
                                            methodName + ". Expected " + typeToString(paramType) +
                                            " but got " + typeToString(argType)));
                        }
                    }

                    // Validation of varargs arguments
                    Type varargsType = parameters.get(fixedParams).getType();
                    // Convert the type `int[]` to `int` to validate each value individually
                    Type baseType = new Type(varargsType.getName(), false);

                    for (int i = fixedParams; i < paramCount; i++) {
                        Type argType = getNodeType(methodCall.getChild(i + 1), table);
                        if (argType != null) {
                            if (!areTypesCompatible(baseType, argType, table)) {
                                addReport(newError(methodCall,
                                        "Incompatible types for argument " + (i + 1) + " of method " +
                                                methodName + ". Expected " + typeToString(baseType) +
                                                " but got " + typeToString(argType)));
                            }
                        }
                    }
                } else {
                    // For normal methods, validate the exact number of arguments
                    if (parameters.size() != paramCount) {
                        addReport(newError(methodCall,
                                "Method " + methodName + " in class " + table.getClassName() +
                                        " cannot be applied to given types. Expected " + parameters.size() +
                                        " arguments but got " + paramCount));
                        return null;
                    }

                    // Validation of normal arguments
                    for (int i = 0; i < parameters.size(); i++) {
                        Type paramType = parameters.get(i).getType();
                        Type argType = getNodeType(methodCall.getChild(i + 1), table);

                        if (argType == null) continue; // Error already reported

                        if (!areTypesCompatible(paramType, argType, table)) {
                            addReport(newError(methodCall,
                                    "Incompatible types for argument " + (i + 1) + " of method " +
                                            methodName + ". Expected " + typeToString(paramType) +
                                            " but got " + typeToString(argType)));
                        }
                    }
                }
            }
        }

        return null;
    }





    // Helper methods
    private Type getNodeType(JmmNode node, SymbolTable table) {
        String kind = node.getKind();
        System.out.println("NODE KIND: " + kind);


        if (kind.equals("IntLiteral") || kind.equals("INTEGER_LITERAL") || kind.equals("Integer")) {
            return new Type("int", false);
        } else if (kind.equals("BooleanLiteral") || kind.equals("BOOLEAN_LITERAL") ||
                  kind.equals("Boolean") || kind.equals("False") ||
                  (kind.equals("VAR_REF_EXPR") && (node.get("name").equals("true") || node.get("name").equals("false")))) {
            return new Type("boolean", false);
        } else if (kind.equals("VarRef") || kind.equals("VAR_REF_EXPR") || kind.equals("Var")) {
        String varName = node.get("name");

        // Special case for true/false literals
        if (varName.equals("true") || varName.equals("false")) {
            return new Type("boolean", false);
        }

        // Check if it's a parameter
        for (Symbol param : table.getParameters(currentMethod)) {
            if (param.getName().equals(varName)) {
                return param.getType();
            }
        }

        // Check if it's a local variable
        for (Symbol local : table.getLocalVariables(currentMethod)) {
            if (local.getName().equals(varName)) {
                return local.getType();
            }
        }

        // Check if it's a field
        for (Symbol field : table.getFields()) {
            if (field.getName().equals(varName)) {
                return field.getType();
            }
        }
        
        // Check if this variable is used as a target of a method call
        JmmNode parent = node.getParent();
        if (parent != null) {
            String parentKind = parent.getKind();
            // Check if parent is a method call node and this is the first child (target)
            if ((parentKind.equals("MethodCall") || parentKind.equals("METHOD_CALL")) && 
                parent.getChildren().size() > 0 && parent.getChildren().get(0) == node) {
                // For imported objects used in method calls, assume they're valid
                // Check if the variable name matches any import
                for (String importName : table.getImports()) {
                    // Clean up the import name (remove brackets if present)
                    String cleanImport = importName.replaceAll("[\\[\\]]", "");
                    if (cleanImport.equals(varName) || cleanImport.endsWith("." + varName)) {
                        // It's an import, return a dummy type that won't cause errors
                        return new Type(varName, false);
                    }
                }
            }
        }
        
        // Variable not found
        addReport(newError(node, "Variable " + varName + " not found"));
        return null;
        } else if (kind.equals("BinaryExpr") || kind.equals("BINARY_EXPR") || kind.equals("BinaryOp")) {
            // For binary operations, check the specific operation if available
            if (node.hasAttribute("op")) {
                String op = node.get("op");

                if (op.equals("<") || op.equals("<=") || op.equals(">") || op.equals(">=") || op.equals("&&")) {
                    return new Type("boolean", false);
                } else {
                    return new Type("int", false);
                }
            } else {
                // If no operation is specified, check the types of operands
                JmmNode left = node.getChild(0);
                JmmNode right = node.getChild(1);

                Type leftType = getNodeType(left, table);
                Type rightType = getNodeType(right, table);

                // If either operand is boolean, the operation is likely logical
                if ((leftType != null && isBooleanType(leftType)) ||
                    (rightType != null && isBooleanType(rightType))) {
                    return new Type("boolean", false);
                } else {
                    return new Type("int", false);
                }
            }
        } else if (kind.equals("ArrayAccess") || kind.equals("ARRAY_ACCESS")) {
            JmmNode array = node.getChild(0);
            Type arrayType = getNodeType(array, table);

            if (arrayType != null && arrayType.isArray()) {
                return new Type(arrayType.getName(), false);
            }

            return null;
        } else if (kind.equals("MethodCall") || kind.equals("METHOD_CALL")) {
            JmmNode object = node.getChild(0);
            String methodName = node.get("name");
            Type objectType = getNodeType(object, table);

            if (objectType == null) {
                return null;
            }

            if (objectType.getName().equals(table.getClassName())) {
                if (table.getMethods().contains(methodName)) {
                    return table.getReturnType(methodName);
                }
            }

            // Assume imported or extended classes' methods return the correct type
            return new Type("int", false); // Default assumption
        } else if (kind.equals("NewIntArray") || kind.equals("NEW_INT_ARRAY")) {
            return new Type("int", true);
        } else if (kind.equals("NewObject") || kind.equals("NEW_OBJECT")) {
            String className = node.get("name");
            return new Type(className, false);
        } else if (kind.equals("Length") || kind.equals("LENGTH")) {
            return new Type("int", false);
        } else if (kind.equals("This") || kind.equals("THIS")) {
            return new Type(table.getClassName(), false);
        } else if (kind.equals("Array") || kind.equals("ARRAY")) {
            if (node.getNumChildren() > 0) {
                Type elementType = getNodeType(node.getChild(0), table);
                if (elementType != null) {
                    return new Type(elementType.getName(), true);
                }
            }
            return null;
        }   else if (kind.equals("Paren")) {
        return getNodeType(node.getChild(0), table);
    }

        // Default case
        return new Type("void", false);
    }

    private boolean isNumericType(Type type) {
        return type.getName().equals("int") && !type.isArray();
    }


    private boolean isBooleanType(Type type) {
        return type.getName().equals("boolean") && !type.isArray();
    }

    private boolean areTypesCompatible(Type expected, Type actual, SymbolTable table) {
        System.out.println("EXPECTED: " + expected + " | ACTUAL: " + actual);

        if (expected.getName().equals(actual.getName()) && expected.isArray() == actual.isArray()) {
            return true;
        }

        if (table.getImports().contains(expected.getName()) && table.getImports().contains(actual.getName())) {
            return true;
        }

        if (!expected.isArray() && !actual.isArray()) {
            String currentClass = actual.getName();
            Set<String> visitedClasses = new HashSet<>();

            // Subir na hierarquia de superclasses até encontrar expected ou null
            while (currentClass != null) {
                if (!visitedClasses.add(currentClass)) {
                    System.out.println("Loop detected! Stopping.");
                    return false; // Previne loop infinito
                }

                if (currentClass.equals(expected.getName())) {
                    return true;
                }

                currentClass = getSuperClassFromTable(currentClass, table);
            }
        }

        return false;
    }
    private String getSuperClassFromTable(String className, SymbolTable table) {
        if (className.equals(table.getClassName())) {
            return table.getSuper();
        }


        for (String importName : table.getImports()) {
            if (importName.endsWith(className)) {
                return table.getSuper();
            }
        }

        return null;
    }


    private String typeToString(Type type) {
        return type.getName() + (type.isArray() ? "[]" : "");
    }
}