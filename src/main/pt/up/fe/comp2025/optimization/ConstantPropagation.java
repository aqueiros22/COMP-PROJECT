package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.JmmNodeImpl;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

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

    private Void visitMethod(JmmNode node, Void unused) {
        consts.clear(); // New constants table for each method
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
            changed = true;
        }
        return null;
    }

    private Void visitReturn(JmmNode node, Void unused) {
        visit(node.getChild(0));
        return null;
    }

    private Void visitIf(JmmNode node, Void unused) {
        // First propagate constants to the condition
        visit(node.getChild(0)); // condition

        // Create a copy of the current constants state
        Map<String, Integer> beforeBranchConstants = new HashMap<>(consts);

        // Collect variables that might be reassigned in either branch
        List<String> reassigned = collectAssignedVars(node.getChild(1)); // then
        reassigned.addAll(collectAssignedVars(node.getChild(2))); // else

        // Remove potentially modified variables from the constants map before visiting branches
        for (String var : reassigned) {
            consts.remove(var);
        }

        // Visit branches with the updated constants map
        visit(node.getChild(1));
        visit(node.getChild(2));
        return null;
    }

    private Void visitWhile(JmmNode node, Void unused) {
        // Save the constant state before processing the while loop
        Map<String, Integer> beforeLoopConstants = new HashMap<>(consts);
        
        // Identify all variables that could be modified in the loop
        Set<String> loopModifiedVars = new HashSet<>(collectAssignedVars(node.getChild(1)));
        
        // Variables used in the condition are potentially modified in the loop body
        Set<String> conditionVars = new HashSet<>(collectUsedVars(node.getChild(0)));
        
        // Selective handling: Remove only variables modified in the loop that appear in the condition
        // This allows constants that don't affect the loop flow to be propagated
        Set<String> variablesToRemove = new HashSet<>(loopModifiedVars);
        variablesToRemove.retainAll(conditionVars);
        
        // Remove modified variables from constants map
        for (String var : variablesToRemove) {
            consts.remove(var);
        }
        
        // Now handle the loop condition
        visit(node.getChild(0));
        
        // Save variables that were in the condition, for the loop body using the current constants
        Map<String, Integer> constsCopy = new HashMap<>(consts);
        
        // Remove all modified variables for the loop body - we've already handled the condition
        for (String var : loopModifiedVars) {
            consts.remove(var);
        }
        
        // Visit the loop body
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
    
    private List<String> collectUsedVars(JmmNode node) {
        List<String> result = new java.util.ArrayList<>();
        for (JmmNode child : node.getDescendants()) {
            if ("Var".equals(child.getKind())) {
                result.add(child.get("name"));
            }
        }
        if ("Var".equals(node.getKind())) {
            result.add(node.get("name"));
        }
        return result;
    }
}

