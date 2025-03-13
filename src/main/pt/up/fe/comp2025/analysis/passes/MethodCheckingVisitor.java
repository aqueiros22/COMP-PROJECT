package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

import java.util.List;

/**
 * Checks method calls and method declarations.
 */
public class MethodCheckingVisitor extends AnalysisVisitor {

    private String currentMethod;

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.METHOD_CALL, this::visitMethodCall);
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        currentMethod = method.get("name");
        return null;
    }

    private Void visitMethodCall(JmmNode methodCall, SymbolTable table) {
        JmmNode object = methodCall.getChild(0);
        String methodName = methodCall.get("name");
        
        // If it's a call on this class
        if (object.getKind().equals("This") || 
            (object.getKind().equals("VarRef") && 
             object.get("name").equals(table.getClassName()))) {
            
            // Check if method exists
            if (!table.getMethods().contains(methodName)) {
                // Check if it might be in the superclass
                if (table.getSuper() == null) {
                    addReport(newError(methodCall, 
                        "Method " + methodName + " not found in class " + table.getClassName()));
                }
            } else {
                // Check parameter count
                List<Symbol> parameters = table.getParameters(methodName);
                int paramCount = methodCall.getNumChildren() - 1;
                
                // Check if the last parameter is a varargs parameter
                boolean hasVarargs = !parameters.isEmpty() && 
                                     parameters.get(parameters.size() - 1).getType().isArray();
                
                if (hasVarargs) {
                    // For varargs, we need at least the number of fixed parameters
                    int fixedParamCount = parameters.size() - 1; // All except the last varargs parameter
                    
                    if (paramCount < fixedParamCount) {
                        addReport(newError(methodCall, 
                            "Method " + methodName + " in class " + table.getClassName() + 
                            " cannot be applied to given types. Expected at least " + fixedParamCount + 
                            " arguments but got " + paramCount));
                    }
                } else if (parameters.size() != paramCount) {
                    // For regular methods, we need exactly the right number of parameters
                    addReport(newError(methodCall, 
                        "Method " + methodName + " in class " + table.getClassName() + 
                        " cannot be applied to given types. Expected " + parameters.size() + 
                        " arguments but got " + paramCount));
                }
            }
        } else if (object.getKind().equals("VarRef")) {
            String objectName = object.get("name");
            
            // Check if the object is imported
            boolean isImported = false;
            for (String importName : table.getImports()) {
                if (importName.endsWith("." + objectName) || importName.equals(objectName)) {
                    isImported = true;
                    break;
                }
            }
            
            // If not imported and not a variable of the current class, report error
            if (!isImported) {
                boolean found = false;
                
                // Check if it's a parameter
                for (Symbol param : table.getParameters(currentMethod)) {
                    if (param.getName().equals(objectName)) {
                        found = true;
                        break;
                    }
                }
                
                // Check if it's a local variable
                if (!found) {
                    for (Symbol local : table.getLocalVariables(currentMethod)) {
                        if (local.getName().equals(objectName)) {
                            found = true;
                            break;
                        }
                    }
                }
                
                // Check if it's a field
                if (!found) {
                    for (Symbol field : table.getFields()) {
                        if (field.getName().equals(objectName)) {
                            found = true;
                            break;
                        }
                    }
                }
                
                if (!found) {
                    addReport(newError(methodCall, 
                        "Cannot resolve symbol " + objectName));
                }
            }
        }
        
        return null;
    }
} 