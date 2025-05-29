package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

/**
 * Specific visitor for handling varargs validation.
 */
public class VarargsVisitor extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.VAR_DECL, this::visitVarDecl);
        addVisit("VarDecl", this::visitVarDecl);
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        // Check if varargs is only at the end of parameter list
        boolean foundVarargs = false;
        int paramCount = 0;
        int varargsPosition = -1;
        
        for (JmmNode child : method.getChildren()) {
            if (child.getKind().equals("Param") || child.getKind().equals(Kind.PARAM.toString())) {
                if (isVarargsParameter(child)) {
                    foundVarargs = true;
                    varargsPosition = paramCount;
                }
                paramCount++;
            }
        }
        
        // If varargs found, ensure it's the last parameter
        if (foundVarargs && varargsPosition != paramCount - 1) {
            addReport(Report.newError(
                Stage.SEMANTIC,
                method.getLine(),
                method.getColumn(),
                "Varargs parameter must be the last parameter in method declaration.",
                null)
            );
        }
        
        return null;
    }

    private Void visitVarDecl(JmmNode varDecl, SymbolTable table) {
        // Check if varargs is being used in variable declarations (not allowed)
        for (JmmNode child : varDecl.getChildren()) {
            if (child.getKind().equals("Type") || child.getKind().equals(Kind.TYPE.toString())) {
                if (child.hasAttribute("isVarargs") && Boolean.parseBoolean(child.get("isVarargs"))) {
                    addReport(Report.newError(
                        Stage.SEMANTIC,
                        varDecl.getLine(),
                        varDecl.getColumn(),
                        "Varargs can only be used in method parameters, not in variable declarations.",
                        null)
                    );
                }
            }
        }
        
        return null;
    }
    
    private boolean isVarargsParameter(JmmNode param) {
        // Check if this parameter has a type child with isVarargs=true
        for (JmmNode typeChild : param.getChildren()) {
            if (typeChild.getKind().equals("Type") || typeChild.getKind().equals(Kind.TYPE.toString())) {
                return typeChild.hasAttribute("isVarargs") && 
                       Boolean.parseBoolean(typeChild.get("isVarargs"));
            }
        }
        return false;
    }
} 