package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

import java.util.List;

/**
 * Checks if method calls have the correct number of arguments.
 */
public class MethodSignatureVisitor extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_CALL, this::visitMethodCall);
        addVisit("MethodCall", this::visitMethodCall);
    }

    private Void visitMethodCall(JmmNode methodCall, SymbolTable table) {
        String methodName = methodCall.get("name");
        
        // Skip if this is a call to an imported method or extended class method
        if (methodCall.getNumChildren() > 0) {
            JmmNode target = methodCall.getChild(0);
            if (isImportedOrExtendedCall(target, table)) {
                return null; // Assume external methods are called correctly
            }
        }
        
        // Check if the method exists in our class
        if (!table.getMethods().contains(methodName)) {
            return null; // Method doesn't exist - let other visitors handle this
        }
        
        List<Symbol> expectedParams = table.getParameters(methodName);
        int numArgs = methodCall.getNumChildren() - 1; // Subtract 1 for the target object
        
        // Check for varargs
        boolean hasVarargs = hasVarargsParameter(methodName, table);
        
        if (hasVarargs) {
            int requiredArgs = expectedParams.size() - 1; // All except varargs
            if (numArgs < requiredArgs) {
                addReport(Report.newError(
                    Stage.SEMANTIC,
                    methodCall.getLine(),
                    methodCall.getColumn(),
                    String.format("Method '%s' expects at least %d arguments but got %d.", 
                                methodName, requiredArgs, numArgs),
                    null)
                );
            }
        } else {
            if (numArgs != expectedParams.size()) {
                addReport(Report.newError(
                    Stage.SEMANTIC,
                    methodCall.getLine(),
                    methodCall.getColumn(),
                    String.format("Method '%s' expects %d arguments but got %d.", 
                                methodName, expectedParams.size(), numArgs),
                    null)
                );
            }
        }
        
        return null;
    }
    
    private boolean isImportedOrExtendedCall(JmmNode target, SymbolTable table) {
        if (target.getKind().equals("Var") || target.getKind().equals("VarRef")) {
            String varName = target.get("name");
            
            // Check if it matches an import
            for (String importName : table.getImports()) {
                String simpleName = importName.substring(importName.lastIndexOf('.') + 1)
                                             .replaceAll("[\\[\\]]", "");
                if (simpleName.equals(varName)) {
                    return true;
                }
            }
        }
        return false;
    }
    
    private boolean hasVarargsParameter(String methodName, SymbolTable table) {
        List<Symbol> params = table.getParameters(methodName);
        if (params.isEmpty()) {
            return false;
        }
        
        // Check if last parameter is an array (indicates varargs)
        Symbol lastParam = params.get(params.size() - 1);
        return lastParam.getType().isArray();
    }
} 