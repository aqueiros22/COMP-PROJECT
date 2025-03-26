package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

/**
 * Checks if 'this' keyword is used inside a static method, which is not allowed.
 */
public class StaticMethodThisVisitor extends AnalysisVisitor {

    private boolean insideStaticMethod = false;
    private String currentMethod = null;

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit("This", this::visitThis);
    }

    private Void visitMethodDecl(JmmNode methodNode, SymbolTable table) {
        // Save the current method name
        currentMethod = methodNode.get("name");
        
        // Check if the method is static
        insideStaticMethod = methodNode.hasAttribute("isStatic") && 
                            Boolean.parseBoolean(methodNode.get("isStatic"));
        
        // Visit all children
        for (JmmNode child : methodNode.getChildren()) {
            visit(child, table);
        }
        
        // Reset state when leaving the method
        insideStaticMethod = false;
        currentMethod = null;
        
        return null;
    }

    private Void visitThis(JmmNode thisNode, SymbolTable table) {
        if (insideStaticMethod) {
            // Create an error report for using 'this' in a static method
            String message = "Cannot use 'this' keyword inside static method '" + currentMethod + "'.";
            addReport(Report.newError(
                Stage.SEMANTIC,
                thisNode.getLine(),
                thisNode.getColumn(),
                message,
                null
            ));
        }
        
        return null;
    }
} 