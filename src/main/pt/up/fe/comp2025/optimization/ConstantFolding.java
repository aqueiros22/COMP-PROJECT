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

    private Void defaultVisit(JmmNode node, Void unused) {
        for (JmmNode child : node.getChildren()) {
            visit(child);
        }
        return null;
    }

    private Void visitBinaryExpr(JmmNode node, Void unused) {
        // Visita os filhos primeiro (bottom-up)
        visit(node.getChild(0));
        visit(node.getChild(1));

        // Recolhe os filhos *após* possível substituição
        JmmNode left = node.getChild(0);
        JmmNode right = node.getChild(1);

        Integer leftVal = getConstValue(left);
        Integer rightVal = getConstValue(right);

        if ("&&".equals(node.get("op"))) {
            Boolean leftBool = getBooleanValue(left);
            Boolean rightBool = getBooleanValue(right);
            if (leftBool != null && rightBool != null) {
                boolean result = leftBool && rightBool;
                JmmNode newNode = new JmmNodeImpl(List.of("Boolean"));
                newNode.put("value", String.valueOf(result));
                node.replace(newNode);
            }
        } else if (leftVal != null && rightVal != null) {
            String op = node.get("op");
            int result = switch (op) {
                case "+" -> leftVal + rightVal;
                case "-" -> leftVal - rightVal;
                case "*" -> leftVal * rightVal;
                case "/" -> rightVal != 0 ? leftVal / rightVal : leftVal;
                default -> leftVal;
            };
            JmmNode newNode = new JmmNodeImpl(List.of("Integer"));
            newNode.put("value", String.valueOf(result));
            node.replace(newNode);
        }

        return null;
    }

    private Boolean getBooleanValue(JmmNode node) {
        if ("Boolean".equals(node.getKind())) {
            return Boolean.parseBoolean(node.get("value"));
        }
        return null;
    }

    private Integer getConstValue(JmmNode node) {
        return switch (node.getKind()) {
            case "Integer" -> Integer.parseInt(node.get("value"));
            default -> null;
        };
    }
}
