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
        addVisit("MethodDecl", this::visitMethod);
        addVisit("AssignStmt", this::visitAssign);
        addVisit("Var", this::visitVar);
        addVisit("ReturnStmt", this::visitReturn);
        addVisit("If", this::visitIf);
        addVisit("While", this::visitWhile);
        setDefaultVisit(this::defaultVisit);
    }

    private Void defaultVisit(JmmNode node, Void unused) {
        for (JmmNode child : node.getChildren()) {
            visit(child);
        }
        return null;
    }

    private Void visitMethod(JmmNode node, Void unused) {
        consts.clear(); // Nova tabela de constantes por método
        return defaultVisit(node, unused);
    }

    private Void visitAssign(JmmNode node, Void unused) {
        JmmNode target = node.getChild(0);
        JmmNode value = node.getChild(1);
        visit(value);

        if ("Var".equals(target.getKind())) {
            String varName = target.get("name");

            if ("Integer".equals(value.getKind())) {
                consts.put(varName, Integer.parseInt(value.get("value")));
            } else {
                consts.remove(varName);
            }
        }

        return null;
    }

    private Void visitVar(JmmNode node, Void unused) {
        String varName = node.get("name");
        Integer constVal = consts.get(varName);
        if (constVal != null) {
            JmmNode newNode = new JmmNodeImpl(List.of("Integer"));
            newNode.put("value", String.valueOf(constVal));
            node.replace(newNode);
        }
        return null;
    }

    private Void visitReturn(JmmNode node, Void unused) {
        visit(node.getChild(0));
        return null;
    }

    private Void visitIf(JmmNode node, Void unused) {
        visit(node.getChild(0)); // condition

        List<String> reassigned = collectAssignedVars(node.getChild(1)); // then
        reassigned.addAll(collectAssignedVars(node.getChild(2))); // else

        for (String var : reassigned) {
            consts.remove(var);
        }

        visit(node.getChild(1));
        visit(node.getChild(2));
        return null;
    }

    private Void visitWhile(JmmNode node, Void unused) {
        visit(node.getChild(0)); // condition

        List<String> reassigned = collectAssignedVars(node.getChild(1));
        for (String var : reassigned) {
            consts.remove(var);
        }

        visit(node.getChild(1));
        return null;
    }

    private List<String> collectAssignedVars(JmmNode node) {
        List<String> result = new java.util.ArrayList<>();
        for (JmmNode child : node.getDescendants()) {
            if ("AssignStmt".equals(child.getKind())) {
                JmmNode target = child.getChild(0);
                if ("Var".equals(target.getKind())) {
                    result.add(target.get("name"));
                }
            }
        }
        return result;
    }
}

