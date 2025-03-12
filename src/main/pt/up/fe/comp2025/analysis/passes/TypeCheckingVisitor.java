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

import java.util.List;
import java.util.Optional;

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
        
        if (lhsType == null || rhsType == null) {
            return null; // Error already reported
        }
        
        if (!areTypesCompatible(lhsType, rhsType, table)) {
            addReport(newError(assignStmt, 
                "Type mismatch in assignment: cannot assign " + 
                typeToString(rhsType) + " to " + typeToString(lhsType)));
        }
        
        return null;
    }

    private Void visitBinaryExpr(JmmNode binaryExpr, SymbolTable table) {
        JmmNode left = binaryExpr.getChild(0);
        JmmNode right = binaryExpr.getChild(1);
        String op = binaryExpr.get("op");
        
        Type leftType = getNodeType(left, table);
        Type rightType = getNodeType(right, table);
        
        if (leftType == null || rightType == null) {
            return null; // Error already reported
        }
        
        // Check operator compatibility
        switch (op) {
            case "+", "-", "*", "/":
                if (!isNumericType(leftType) || !isNumericType(rightType)) {
                    addReport(newError(binaryExpr, 
                        "Operator '" + op + "' cannot be applied to " + 
                        typeToString(leftType) + ", " + typeToString(rightType)));
                }
                break;
            case "<", "<=", ">", ">=":
                if (!isNumericType(leftType) || !isNumericType(rightType)) {
                    addReport(newError(binaryExpr, 
                        "Operator '" + op + "' cannot be applied to " + 
                        typeToString(leftType) + ", " + typeToString(rightType)));
                }
                break;
            case "&&":
                if (!isBooleanType(leftType) || !isBooleanType(rightType)) {
                    addReport(newError(binaryExpr, 
                        "Operator '&&' cannot be applied to " + 
                        typeToString(leftType) + ", " + typeToString(rightType)));
                }
                break;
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
                // Check parameter types
                List<Symbol> parameters = table.getParameters(methodName);
                int paramCount = methodCall.getNumChildren() - 1;
                
                if (parameters.size() != paramCount) {
                    addReport(newError(methodCall, 
                        "Method " + methodName + " in class " + table.getClassName() + 
                        " cannot be applied to given types. Expected " + parameters.size() + 
                        " arguments but got " + paramCount));
                } else {
                    for (int i = 0; i < parameters.size(); i++) {
                        Type paramType = parameters.get(i).getType();
                        Type argType = getNodeType(methodCall.getChild(i + 1), table);
                        
                        if (argType == null) {
                            continue; // Error already reported
                        }
                        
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
        if (node.getKind().equals("IntLiteral")) {
            return new Type("int", false);
        } else if (node.getKind().equals("BooleanLiteral")) {
            return new Type("boolean", false);
        } else if (node.getKind().equals("VarRef")) {
            String varName = node.get("name");
            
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
            
            // Variable not found
            addReport(newError(node, "Variable " + varName + " not found"));
            return null;
        } else if (node.getKind().equals("BinaryExpr")) {
            String op = node.get("op");
            
            if (op.equals("<") || op.equals("<=") || op.equals(">") || op.equals(">=") || op.equals("&&")) {
                return new Type("boolean", false);
            } else {
                return new Type("int", false);
            }
        } else if (node.getKind().equals("ArrayAccess")) {
            JmmNode array = node.getChild(0);
            Type arrayType = getNodeType(array, table);
            
            if (arrayType != null && arrayType.isArray()) {
                return new Type(arrayType.getName(), false);
            }
            
            return null;
        } else if (node.getKind().equals("MethodCall")) {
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
        } else if (node.getKind().equals("NewIntArray")) {
            return new Type("int", true);
        } else if (node.getKind().equals("NewObject")) {
            String className = node.get("name");
            return new Type(className, false);
        } else if (node.getKind().equals("Length")) {
            return new Type("int", false);
        } else if (node.getKind().equals("This")) {
            return new Type(table.getClassName(), false);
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
        // Same type
        if (expected.getName().equals(actual.getName()) && expected.isArray() == actual.isArray()) {
            return true;
        }
        
        // Check inheritance for objects
        if (!expected.isArray() && !actual.isArray() && 
            !isNumericType(expected) && !isBooleanType(expected) &&
            !isNumericType(actual) && !isBooleanType(actual)) {
            
            // If expected is the class we're analyzing
            if (expected.getName().equals(table.getClassName())) {
                return actual.getName().equals(table.getSuper());
            }
            
            // If actual is the class we're analyzing
            if (actual.getName().equals(table.getClassName()) && table.getSuper() != null) {
                return expected.getName().equals(table.getSuper());
            }
            
            // For imported types, assume compatibility
            if (table.getImports().contains(expected.getName()) || 
                table.getImports().contains(actual.getName())) {
                return true;
            }
        }
        
        return false;
    }

    private String typeToString(Type type) {
        return type.getName() + (type.isArray() ? "[]" : "");
    }
} 