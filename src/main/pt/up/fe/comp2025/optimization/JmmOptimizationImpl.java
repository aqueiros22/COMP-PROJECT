package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.JmmSemanticsResult;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ollir.JmmOptimization;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.comp2025.CompilerConfig;

import java.util.Collections;

public class JmmOptimizationImpl implements JmmOptimization {

    @Override
    public OllirResult toOllir(JmmSemanticsResult semanticsResult) {
        // Extract the AST and symbol table from the semantics result
        JmmNode rootNode = semanticsResult.getRootNode();
        SymbolTable symbolTable = semanticsResult.getSymbolTable();

        // Use a visitor pattern to traverse the AST and generate OLLIR code
        OllirGeneratorVisitor ollirVisitor = new OllirGeneratorVisitor(symbolTable);
        String ollirCode = ollirVisitor.visit(rootNode);
        System.out.println("Generated OLLIR Code:");
        System.out.println(ollirCode);

        // Return the OLLIR result
        return new OllirResult(semanticsResult, ollirCode, semanticsResult.getReports());
    }

    @Override
    public JmmSemanticsResult optimize(JmmSemanticsResult semanticsResult) {

        if (CompilerConfig.getOptimize(semanticsResult.getConfig())) {
            new ConstantPropagation().visit(semanticsResult.getRootNode(), null);
            System.out.println("AST após a otimização de propagação de constantes:");
            System.out.println(semanticsResult); // Exibe a árvore depois da otimização
        }

        return semanticsResult;
    }

    @Override
    public OllirResult optimize(OllirResult ollirResult) {

        //TODO: Do your OLLIR-based optimizations here

        return ollirResult;
    }


}
