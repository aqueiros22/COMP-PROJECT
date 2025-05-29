package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

import java.util.HashSet;
import java.util.Set;

/**
 * Checks for duplicate local variables and imports.
 */
public class DuplicateVisitor extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.IMPORT_DECL, this::visitImportDecl);
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        Set<String> localVarNames = new HashSet<>();
        
        // Check for duplicate local variables in the method
        for (JmmNode child : method.getChildren()) {
            if (child.getKind().equals("VarDecl") || child.getKind().equals(Kind.VAR_DECL.toString())) {
                String varName = child.get("name");
                if (!localVarNames.add(varName)) {
                    addReport(Report.newError(
                        Stage.SEMANTIC,
                        child.getLine(),
                        child.getColumn(),
                        String.format("Duplicate local variable '%s'.", varName),
                        null)
                    );
                }
            }
        }
        
        return null;
    }

    private Void visitImportDecl(JmmNode importDecl, SymbolTable table) {
        // Check for duplicate imports (same simple name after last dot)
        Set<String> importSimpleNames = new HashSet<>();
        
        for (String importName : table.getImports()) {
            String simpleName = getSimpleName(importName);
            if (!importSimpleNames.add(simpleName)) {
                addReport(Report.newError(
                    Stage.SEMANTIC,
                    importDecl.getLine(),
                    importDecl.getColumn(),
                    String.format("Duplicate import with simple name '%s'.", simpleName),
                    null)
                );
            }
        }
        
        return null;
    }
    
    private String getSimpleName(String fullyQualifiedName) {
        // Remove brackets if present [ClassName] -> ClassName
        String cleaned = fullyQualifiedName.replaceAll("[\\[\\]]", "");
        
        // Get the name after the last dot
        if (cleaned.contains(".")) {
            return cleaned.substring(cleaned.lastIndexOf('.') + 1);
        }
        return cleaned;
    }
} 