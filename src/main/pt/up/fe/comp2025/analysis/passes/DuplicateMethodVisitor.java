package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

import java.util.HashMap;
import java.util.Map;

/**
 * Checks for duplicate method declarations in a class.
 */
public class DuplicateMethodVisitor extends AnalysisVisitor {

    private final Map<String, JmmNode> methodDeclarations = new HashMap<>();

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
    }

    private Void visitMethodDecl(JmmNode methodNode, SymbolTable table) {
        String methodName = methodNode.get("name");
        
        // Skip main method for simplicity
        if (methodName.equals("main")) {
            return null;
        }
        
        // Check if we've already seen this method
        if (methodDeclarations.containsKey(methodName)) {
            JmmNode originalDecl = methodDeclarations.get(methodName);
            
            // Create an error report for the duplicate method
            String message = "Duplicate method declaration: '" + methodName + "' was already declared at line " + 
                             originalDecl.getLine() + ", column " + originalDecl.getColumn();
            
            addReport(Report.newError(
                Stage.SEMANTIC,
                methodNode.getLine(),
                methodNode.getColumn(),
                message,
                null
            ));
        } else {
            // First time seeing this method, add it to our map
            methodDeclarations.put(methodName, methodNode);
        }
        
        return null;
    }
} 