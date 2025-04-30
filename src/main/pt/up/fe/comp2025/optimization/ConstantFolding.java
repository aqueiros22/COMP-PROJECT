package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.JmmNodeImpl;

import java.util.List;

import static pt.up.fe.comp2025.ast.Kind.*;

public class ConstantFolding extends AJmmVisitor<Void, Void> {

    @Override
    protected void buildVisitor() {
        addVisit("BinaryExpr", this::visitBinaryExpr);
        setDefaultVisit(this::defaultVisit);
    }
    private boolean changed = false;

    public boolean didChange() {
        return changed;
    }

    private Void defaultVisit(JmmNode node, Void unused) {
        for (JmmNode child : node.getChildren()) {
            visit(child);
        }
        return null;
    }

    private Void visitBinaryExpr(JmmNode node, Void unused) {
        // Visit children first (bottom-up)
        visit(node.getChild(0));
        visit(node.getChild(1));

        // Get the children after possible substitution
        JmmNode left = node.getChild(0);
        JmmNode right = node.getChild(1);
        String op = node.get("op");

        // Handle boolean operations
        if ("&&".equals(op) || "||".equals(op) || "<".equals(op) || ">".equals(op) || "==".equals(op)) {
            handleBooleanOperation(node, left, right, op);
        } 
        // Handle arithmetic operations
        else if ("+".equals(op) || "-".equals(op) || "*".equals(op) || "/".equals(op)) {
            handleArithmeticOperation(node, left, right, op);
        }

        return null;
    }

    private void handleBooleanOperation(JmmNode node, JmmNode left, JmmNode right, String op) {
        if ("&&".equals(op)) {
            Boolean leftBool = getBooleanValue(left);
            Boolean rightBool = getBooleanValue(right);
            
            if (leftBool != null && rightBool != null) {
                boolean result = leftBool && rightBool;
                replaceBooleanValue(node, result);
            }
        } else if ("||".equals(op)) {
            Boolean leftBool = getBooleanValue(left);
            Boolean rightBool = getBooleanValue(right);
            
            if (leftBool != null && rightBool != null) {
                boolean result = leftBool || rightBool;
                replaceBooleanValue(node, result);
            }
        } else {
            // Comparison operations
            Integer leftInt = getIntValue(left);
            Integer rightInt = getIntValue(right);
            
            if (leftInt != null && rightInt != null) {
                boolean result = false;
                switch (op) {
                    case "<":
                        result = leftInt < rightInt;
                        break;
                    case ">":
                        result = leftInt > rightInt;
                        break;
                    case "==":
                        result = leftInt.equals(rightInt);
                        break;
                }
                replaceBooleanValue(node, result);
            }
        }
    }

    private void handleArithmeticOperation(JmmNode node, JmmNode left, JmmNode right, String op) {
        Integer leftVal = getIntValue(left);
        Integer rightVal = getIntValue(right);
        
        if (leftVal != null && rightVal != null) {
            int result;
            switch (op) {
                case "+":
                    result = leftVal + rightVal;
                    break;
                case "-":
                    result = leftVal - rightVal;
                    break;
                case "*":
                    result = leftVal * rightVal;
                    break;
                case "/":
                    // Prevent division by zero
                    result = rightVal != 0 ? leftVal / rightVal : leftVal;
                    break;
                default:
                    return; // Unknown operator
            }
            replaceIntValue(node, result);
        }
    }

    private void replaceBooleanValue(JmmNode node, boolean value) {
        JmmNode newNode = new JmmNodeImpl(List.of("Boolean"));
        newNode.put("value", String.valueOf(value));
        node.replace(newNode);
        changed = true;
    }

    private void replaceIntValue(JmmNode node, int value) {
        JmmNode newNode = new JmmNodeImpl(List.of("Integer"));
        newNode.put("value", String.valueOf(value));
        node.replace(newNode);
        changed = true;
    }

    private Boolean getBooleanValue(JmmNode node) {
        if ("Boolean".equals(node.getKind())) {
            return Boolean.parseBoolean(node.get("value"));
        }
        return null;
    }

    private Integer getIntValue(JmmNode node) {
        if ("Integer".equals(node.getKind())) {
            return Integer.parseInt(node.get("value"));
        }
        return null;
    }
}
