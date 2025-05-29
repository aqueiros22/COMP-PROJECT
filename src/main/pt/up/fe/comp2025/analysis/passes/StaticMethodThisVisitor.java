package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

/**
 * Checks if 'this' is being used incorrectly in static methods.
 * 'this' is allowed in non-static methods, including as method arguments.
 */
public class StaticMethodThisVisitor extends AnalysisVisitor {

    private boolean inStaticMethod = false;
    private String currentMethod;

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.THIS, this::visitThis);
        addVisit("This", this::visitThis);
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        currentMethod = method.get("name");
        
        // Check if this is a static method
        inStaticMethod = method.hasAttribute("isStatic") && 
                        Boolean.parseBoolean(method.get("isStatic"));
        
        // Also check for main method which is always static
        if ("main".equals(currentMethod)) {
            inStaticMethod = true;
        }
        
        return null;
    }

    private Void visitThis(JmmNode thisNode, SymbolTable table) {
        if (inStaticMethod) {
            addReport(Report.newError(
                Stage.SEMANTIC,
                thisNode.getLine(),
                thisNode.getColumn(),
                String.format("Cannot use 'this' in static method '%s'.", currentMethod),
                null)
            );
        }
        
        return null;
    }
} 