package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

/**
 * Checks if instantiated classes are properly imported, local, or superclasses.
 */
public class ObjectInstantiationVisitor extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(Kind.NEW_OBJECT, this::visitNewObject);
        addVisit("NewObject", this::visitNewObject);
    }

    private Void visitNewObject(JmmNode newObject, SymbolTable table) {
        String className = newObject.get("name");
        
        // Check if it's the current class
        if (className.equals(table.getClassName())) {
            return null; // Valid - instantiating own class
        }
        
        // Check if it's the superclass
        String superClass = table.getSuper();
        if (superClass != null && className.equals(superClass)) {
            return null; // Valid - instantiating superclass
        }
        
        // Check if it's imported
        if (isClassImported(className, table)) {
            return null; // Valid - class is imported
        }
        
        // If we reach here, the class is not imported, not local, and not superclass
        String message = String.format("Cannot instantiate class '%s' - class must be imported, local, or superclass.", 
                                      className);
        addReport(Report.newError(
            Stage.SEMANTIC,
            newObject.getLine(),
            newObject.getColumn(),
            message,
            null)
        );
        
        return null;
    }
    
    private boolean isClassImported(String className, SymbolTable table) {
        for (String importName : table.getImports()) {
            // Handle different import formats
            String cleanImport = importName.replaceAll("[\\[\\]]", ""); // Remove brackets
            
            // Direct match
            if (cleanImport.equals(className)) {
                return true;
            }
            
            // Check if it's a fully qualified import
            if (cleanImport.contains(".")) {
                String[] parts = cleanImport.split("\\.");
                String simpleName = parts[parts.length - 1];
                if (simpleName.equals(className)) {
                    return true;
                }
            }
        }
        return false;
    }
} 