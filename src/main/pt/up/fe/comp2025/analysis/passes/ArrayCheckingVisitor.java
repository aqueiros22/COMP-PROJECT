package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

/**
 * Checks array operations.
 */
public class ArrayCheckingVisitor extends AnalysisVisitor {

    private String currentMethod;

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.ARRAY_ACCESS, this::visitArrayAccess);
        addVisit(Kind.LENGTH, this::visitLength);
        addVisit(Kind.ARRAY, this::visitArrayInit);
    }


    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        currentMethod = method.get("name");

        // Check if varargs is the last parameter
        var parameters = table.getParameters(currentMethod);
        for (int i = 0; i < parameters.size(); i++) {
            Symbol param = parameters.get(i);
            if (param.getType().isArray() && i != parameters.size() - 1) {
                addReport(newError(method,
                        "Varargs must be the last parameter in the method declaration"));
                break;
            }
        }

        return null;
    }



    private Void visitArrayAccess(JmmNode arrayAccess, SymbolTable table) {
        JmmNode array = arrayAccess.getChild(0);
        JmmNode index = arrayAccess.getChild(1);
        
        // Check if array is actually an array
        if (array.getKind().equals("VarRef")) {
            String arrayName = array.get("name");
            boolean isArray = false;
            
            // Check parameters
            for (Symbol param : table.getParameters(currentMethod)) {
                if (param.getName().equals(arrayName)) {
                    if (param.getType().isArray()) {
                        isArray = true;
                    }
                    break;
                }
            }
            
            // Check local variables
            if (!isArray) {
                for (Symbol local : table.getLocalVariables(currentMethod)) {
                    if (local.getName().equals(arrayName)) {
                        if (local.getType().isArray()) {
                            isArray = true;
                        }
                        break;
                    }
                }
            }
            
            // Check fields
            if (!isArray) {
                for (Symbol field : table.getFields()) {
                    if (field.getName().equals(arrayName)) {
                        if (field.getType().isArray()) {
                            isArray = true;
                        }
                        break;
                    }
                }
            }
            
            if (!isArray) {
                addReport(newError(arrayAccess, 
                    "Type mismatch: cannot use array access on non-array type"));
            }
        }
        
        // Check if index is an integer
        if (index.getKind().equals("VarRef")) {
            String indexName = index.get("name");
            boolean isInt = false;
            
            // Check parameters
            for (Symbol param : table.getParameters(currentMethod)) {
                if (param.getName().equals(indexName)) {
                    if (param.getType().getName().equals("int") && !param.getType().isArray()) {
                        isInt = true;
                    }
                    break;
                }
            }
            
            // Check local variables
            if (!isInt) {
                for (Symbol local : table.getLocalVariables(currentMethod)) {
                    if (local.getName().equals(indexName)) {
                        if (local.getType().getName().equals("int") && !local.getType().isArray()) {
                            isInt = true;
                        }
                        break;
                    }
                }
            }
            
            // Check fields
            if (!isInt) {
                for (Symbol field : table.getFields()) {
                    if (field.getName().equals(indexName)) {
                        if (field.getType().getName().equals("int") && !field.getType().isArray()) {
                            isInt = true;
                        }
                        break;
                    }
                }
            }
            
            if (!isInt) {
                addReport(newError(arrayAccess, 
                    "Type mismatch: array index must be an integer"));
            }
        }
        
        return null;
    }

    private Void visitLength(JmmNode length, SymbolTable table) {
        JmmNode object = length.getChild(0);
        
        // Check if object is an array
        if (object.getKind().equals("VarRef")) {
            String objectName = object.get("name");
            boolean isArray = false;
            
            // Check parameters
            for (Symbol param : table.getParameters(currentMethod)) {
                if (param.getName().equals(objectName)) {
                    if (param.getType().isArray()) {
                        isArray = true;
                    }
                    break;
                }
            }
            
            // Check local variables
            if (!isArray) {
                for (Symbol local : table.getLocalVariables(currentMethod)) {
                    if (local.getName().equals(objectName)) {
                        if (local.getType().isArray()) {
                            isArray = true;
                        }
                        break;
                    }
                }
            }
            
            // Check fields
            if (!isArray) {
                for (Symbol field : table.getFields()) {
                    if (field.getName().equals(objectName)) {
                        if (field.getType().isArray()) {
                            isArray = true;
                        }
                        break;
                    }
                }
            }
            
            if (!isArray) {
                addReport(newError(length, 
                    "The length property is only available for arrays"));
            }
        }
        
        return null;
    }

    private Void visitArrayInit(JmmNode arrayInit, SymbolTable table) {
        // Check that all elements in the array initialization have the same type
        if (arrayInit.getNumChildren() > 0) {
            JmmNode firstElement = arrayInit.getChild(0);
            String firstKind = firstElement.getKind();
            
            for (int i = 1; i < arrayInit.getNumChildren(); i++) {
                JmmNode element = arrayInit.getChild(i);
                if (!element.getKind().equals(firstKind)) {
                    addReport(newError(arrayInit, 
                        "Array elements must all be of the same type"));
                    break;
                }
            }
        }
        
        return null;
    }
} 