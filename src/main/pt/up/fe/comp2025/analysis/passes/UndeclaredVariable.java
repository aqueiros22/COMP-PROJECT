package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.specs.util.SpecsCheck;

import java.util.HashSet;
import java.util.Set;

/**
 * Checks if the type of the expression in a return statement is compatible with the method return type.
 *
 * @author JBispo
 */
public class UndeclaredVariable extends AnalysisVisitor {

    private String currentMethod;
    // Add a set to track variables that have already been reported
    private Set<String> reportedVariables = new HashSet<>();

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.VAR_REF_EXPR, this::visitVarRefExpr);
        addVisit("Var", this::visitVarRefExpr); // Add this to handle "Var" nodes as well
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        currentMethod = method.get("name");
        // Clear the set of reported variables when entering a new method
        reportedVariables.clear();
        return null;
    }

    private Void visitVarRefExpr(JmmNode varRefExpr, SymbolTable table) {
        SpecsCheck.checkNotNull(currentMethod, () -> "Expected current method to be set");

        // Check if exists a parameter or variable declaration with the same name as the variable reference
        var varRefName = varRefExpr.get("name");

        // Skip if we've already reported this variable in the current method
        if (reportedVariables.contains(varRefName)) {
            return null;
        }
        
        // IMPORTANT: Check if this variable is used as a target of a method call
        // If it is, we assume it's valid and skip the check entirely
        JmmNode parent = varRefExpr.getParent();
        if (parent != null) {
            String parentKind = parent.getKind();
            // Check if parent is a method call node (using different possible representations)
            if ((parentKind.equals("MethodCall") || parentKind.equals("METHOD_CALL") || 
                 parentKind.equals(Kind.METHOD_CALL.toString())) && 
                parent.getChildren().size() > 0 && parent.getChildren().get(0) == varRefExpr) {
                // This variable is the target of a method call, skip all checks
                return null;
            }
        }

        // Var is a parameter, return
        if (table.getParameters(currentMethod).stream()
                .anyMatch(param -> param.getName().equals(varRefName))) {
            return null;
        }

        // Var is a declared variable, return
        if (table.getLocalVariables(currentMethod).stream()
                .anyMatch(varDecl -> varDecl.getName().equals(varRefName))) {
            return null;
        }

        // Var is a field, return
        if (table.getFields().stream()
                .anyMatch(field -> field.getName().equals(varRefName))) {
            return null;
        }

        // Special case for true/false literals
        if (varRefName.equals("true") || varRefName.equals("false")) {
            return null;
        }
        
        // Check if the variable is an import name
        for (String importedName : table.getImports()) {
            // Check exact match or if it's part of an import path
            if (importedName.equals(varRefName) || 
                importedName.endsWith("." + varRefName) || 
                importedName.startsWith(varRefName + ".")) {
                return null;
            }
        }

        // Add to the set of reported variables
        reportedVariables.add(varRefName);

        // Create error report
        var message = String.format("Variable '%s' does not exist.", varRefName);
        addReport(Report.newError(
                Stage.SEMANTIC,
                varRefExpr.getLine(),
                varRefExpr.getColumn(),
                message,
                null)
        );

        return null;
    }
}
