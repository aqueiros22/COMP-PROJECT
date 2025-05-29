package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

/**
 * Checks if fields are being accessed in static methods.
 */
public class StaticFieldAccessVisitor extends AnalysisVisitor {

    private boolean inStaticMethod = false;
    private String currentMethod;

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.VAR_REF_EXPR, this::visitVarRef);
        addVisit("Var", this::visitVarRef);
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        currentMethod = method.get("name");
        
        // Check if this is a static method
        inStaticMethod = method.hasAttribute("isStatic") && 
                        Boolean.parseBoolean(method.get("isStatic"));
        
        // Main method is always static
        if ("main".equals(currentMethod)) {
            inStaticMethod = true;
        }
        
        return null;
    }

    private Void visitVarRef(JmmNode varRef, SymbolTable table) {
        if (!inStaticMethod) {
            return null; // Not in static method, field access is allowed
        }
        
        String varName = varRef.get("name");
        
        // Check if this variable is a field
        for (Symbol field : table.getFields()) {
            if (field.getName().equals(varName)) {
                // Check if it's not a parameter or local variable in current method
                if (!isParameterOrLocal(varName, table)) {
                    addReport(Report.newError(
                        Stage.SEMANTIC,
                        varRef.getLine(),
                        varRef.getColumn(),
                        String.format("Cannot access field '%s' from static method '%s'.", 
                                    varName, currentMethod),
                        null)
                    );
                }
                break;
            }
        }
        
        return null;
    }
    
    private boolean isParameterOrLocal(String varName, SymbolTable table) {
        // Check parameters
        for (Symbol param : table.getParameters(currentMethod)) {
            if (param.getName().equals(varName)) {
                return true;
            }
        }
        
        // Check local variables
        for (Symbol local : table.getLocalVariables(currentMethod)) {
            if (local.getName().equals(varName)) {
                return true;
            }
        }
        
        return false;
    }
} 