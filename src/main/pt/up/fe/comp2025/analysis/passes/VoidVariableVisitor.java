package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

/**
 * Checks if variables are being declared with void type, which is invalid.
 * Only methods can have void return type, not variables.
 */
public class VoidVariableVisitor extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(Kind.VAR_DECL, this::visitVarDecl);
        addVisit(Kind.PARAM, this::visitParam);
        addVisit("VarDecls", this::visitVarDeclStmt); // For variable declaration statements
    }

    private Void visitVarDecl(JmmNode varDecl, SymbolTable table) {
        checkVoidType(varDecl, "variable declaration");
        return null;
    }

    private Void visitParam(JmmNode param, SymbolTable table) {
        checkVoidType(param, "parameter");
        return null;
    }

    private Void visitVarDeclStmt(JmmNode varDeclStmt, SymbolTable table) {
        checkVoidType(varDeclStmt, "variable declaration");
        return null;
    }

    private void checkVoidType(JmmNode node, String context) {
        // Check if this node has a type child
        for (JmmNode child : node.getChildren()) {
            if (child.getKind().equals("Type") || child.getKind().equals(Kind.TYPE.toString())) {
                String typeName = child.get("name");
                if ("void".equals(typeName)) {
                    String varName = node.get("name");
                    String message = String.format("Variable '%s' cannot be declared with void type in %s.", 
                                                  varName, context);
                    addReport(Report.newError(
                        Stage.SEMANTIC,
                        node.getLine(),
                        node.getColumn(),
                        message,
                        null)
                    );
                }
                break; // Only check the first Type child
            }
        }
    }
} 