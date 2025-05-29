package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

import java.util.Set;

/**
 * Checks if keywords are being used as variable identifiers.
 */
public class KeywordAsIdentifierVisitor extends AnalysisVisitor {

    // Keywords defined in the grammar that should not be used as identifiers
    private static final Set<String> KEYWORDS = Set.of(
        "class", "else", "extends", "if", "import", "int", "new", "public", 
        "return", "static", "this", "void", "while", "true", "false", "main",
        "boolean", "for" // Adding 'for' and 'boolean' as they're mentioned in the test
    );

    @Override
    public void buildVisitor() {
        addVisit(Kind.VAR_DECL, this::visitVarDecl);
        addVisit(Kind.PARAM, this::visitParam);
        addVisit("VarDecls", this::visitVarDeclStmt); // For variable declaration statements
    }

    private Void visitVarDecl(JmmNode varDecl, SymbolTable table) {
        String varName = varDecl.get("name");
        checkKeywordUsage(varName, varDecl, "variable declaration");
        return null;
    }

    private Void visitParam(JmmNode param, SymbolTable table) {
        String paramName = param.get("name");
        checkKeywordUsage(paramName, param, "parameter");
        return null;
    }

    private Void visitVarDeclStmt(JmmNode varDeclStmt, SymbolTable table) {
        String varName = varDeclStmt.get("name");
        checkKeywordUsage(varName, varDeclStmt, "variable declaration");
        return null;
    }

    private void checkKeywordUsage(String identifier, JmmNode node, String context) {
        if (KEYWORDS.contains(identifier)) {
            String message = String.format("Cannot use keyword '%s' as identifier in %s.", 
                                          identifier, context);
            addReport(Report.newError(
                Stage.SEMANTIC,
                node.getLine(),
                node.getColumn(),
                message,
                null)
            );
        }
    }
} 