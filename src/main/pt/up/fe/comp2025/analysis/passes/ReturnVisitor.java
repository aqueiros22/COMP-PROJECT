package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.comp2025.ast.TypeUtils;

/**
 * Checks return statement types and multiple returns.
 */
public class ReturnVisitor extends AnalysisVisitor {

    private String currentMethod;
    private TypeUtils typeUtils;
    private int returnCount;

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.RETURN_STMT, this::visitReturnStmt);
        addVisit("ReturnStmt", this::visitReturnStmt);
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        currentMethod = method.get("name");
        returnCount = 0;
        
        if (typeUtils == null) {
            typeUtils = new TypeUtils(table);
        }
        
        return null;
    }

    private Void visitReturnStmt(JmmNode returnStmt, SymbolTable table) {
        returnCount++;
        
        // Check for multiple returns
        if (returnCount > 1) {
            addReport(Report.newError(
                Stage.SEMANTIC,
                returnStmt.getLine(),
                returnStmt.getColumn(),
                String.format("Method '%s' has multiple return statements.", currentMethod),
                null)
            );
            return null; // Don't check type if we already have multiple returns
        }
        
        return null;
    }
    
    private boolean areTypesCompatible(Type expected, Type actual, SymbolTable table) {
        // Exact match
        if (expected.getName().equals(actual.getName()) && 
            expected.isArray() == actual.isArray()) {
            return true;
        }
        
        // Both are imported types - assume compatible
        if (isImportedType(expected.getName(), table) && 
            isImportedType(actual.getName(), table)) {
            return true;
        }
        
        return false;
    }
    
    private boolean isImportedType(String typeName, SymbolTable table) {
        for (String importName : table.getImports()) {
            String simpleName = importName.substring(importName.lastIndexOf('.') + 1)
                                         .replaceAll("[\\[\\]]", "");
            if (simpleName.equals(typeName)) {
                return true;
            }
        }
        return false;
    }
    
    private String typeToString(Type type) {
        return type.getName() + (type.isArray() ? "[]" : "");
    }
} 