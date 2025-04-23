package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.JmmNodeImpl;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static pt.up.fe.comp2025.ast.Kind.*;

public class ConstantPropagation extends AJmmVisitor<Void, Void> {

    private final Map<String, Integer> consts = new HashMap<>();

    @Override
    protected void buildVisitor() {
        System.out.println("Building ConstantPropagation visitor");
        addVisit(ASSIGN_STMT, this::visitAssign);
        addVisit(BINARY_EXPR, this::visitBinaryExpr);
        addVisit(RETURN_STMT, this::visitReturnStmt);
        setDefaultVisit(this::defaultVisit);
    }

    private Void defaultVisit(JmmNode jmmNode, Void unused) {
        System.out.println("Visiting node: " + jmmNode.getKind());
        System.out.println("Number of children: " + jmmNode.getChildren().size());
        for (JmmNode child : jmmNode.getChildren()) {
            System.out.println("Visiting child: " + child.getKind());
            visit(child); // Ensure child nodes are visited
        }
        return null;
    }
    private Void visitAssign(JmmNode node, Void unused) {
        System.out.println("Visiting node: " + node.getKind());
        JmmNode target = node.getChild(0);
        JmmNode value = node.getChild(1);

        visit(value); // Recursively propagate

        // If the value is a constant integer and the target is a variable, store it
        if ("Integer".equals(value.getKind()) && "Var".equals(target.getKind())) {
            String varName = target.get("name");
            int constVal = Integer.parseInt(value.get("value"));
            consts.put(varName, constVal);
        }

        return null;
    }

    private Void visitReturnStmt(JmmNode node, Void unused) {
        System.out.println("Visiting ReturnStmt node: " + node.getKind());

        JmmNode returnExpr = node.getChild(0);  // A expressão dentro do ReturnStmt

        visit(returnExpr);  // Recursivamente visita o nó, propagando as constantes

        // Se a expressão for uma BinaryExpr (expressão binária), chamamos diretamente o visitBinaryExpr
        if ("BinaryExpr".equals(returnExpr.getKind())) {
            return visitBinaryExpr(returnExpr, unused);
        }

        // Se a expressão for uma referência de variável (VarRefExpr), tentamos obter o valor constante
        if ("Var".equals(returnExpr.getKind())) {
            String varName = returnExpr.get("name");  // O nome da variável referenciada
            Integer varValue = consts.get(varName);   // Obtém o valor constante associado a esta variável

            // Se a variável tem um valor constante, substituímos a referência pela constante
            if (varValue != null) {
                JmmNode newExpr = new JmmNodeImpl(List.of("Integer"));
                newExpr.put("value", String.valueOf(varValue));

                // Substitui a referência de variável pelo valor constante
                returnExpr.replace(newExpr);
                System.out.println("Substituído referência de " + varName + " por " + varValue);
            }
        }

        return null;
    }





    private Void visitBinaryExpr(JmmNode node, Void unused) {
        System.out.println("Visiting BinaryExpr node: " + node.getKind());

        JmmNode left = node.getChild(0);
        JmmNode right = node.getChild(1);

        visit(left);
        visit(right);

        Integer leftVal = getConstValue(left);
        Integer rightVal = getConstValue(right);
        System.out.println("node operation: " + node.get("op"));

        // Check if we have a boolean AND operation and handle it
        if ("&&".equals(node.get("op"))) {
            Boolean leftBool = getBooleanValue(left);
            Boolean rightBool = getBooleanValue(right);
            System.out.println("leftBool: " + leftBool);
            System.out.println("rightBool: " + rightBool);
            if (leftBool != null && rightBool != null) {
                // Propagate the result of the AND operation directly
                boolean result = leftBool && rightBool;
                JmmNode newNode = new JmmNodeImpl(List.of("Boolean"));
                newNode.put("value", String.valueOf(result));
                node.replace(newNode);
                System.out.println("Replaced && operation with Boolean (value: " + result + ")");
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
        System.out.println("getBooleanValue recebeu um nó do tipo: " + node.getKind());
        if ("Boolean".equals(node.getKind())) {
            return Boolean.parseBoolean(node.get("value"));
        }
        return null;
    }


    private Integer getConstValue(JmmNode node) {
        Integer result = switch (node.getKind()) {
            case "Integer" -> Integer.parseInt(node.get("value"));
            case "Var" -> consts.get(node.get("name"));
            default -> null;
        };

        // Imprimir o tipo de nó e o valor retornado
        System.out.println("Processing node: " + node.getKind() + " -> Result: " + result);

        return result;
    }

}
