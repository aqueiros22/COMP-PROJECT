package pt.up.fe.comp2025.analysis;

import pt.up.fe.comp.jmm.analysis.JmmAnalysis;
import pt.up.fe.comp.jmm.analysis.JmmSemanticsResult;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.parser.JmmParserResult;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.ReportType;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.passes.*;
import pt.up.fe.comp2025.symboltable.JmmSymbolTableBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Implementation of the semantic analysis stage.
 */
public class JmmAnalysisImpl implements JmmAnalysis {

    /**
     * Analysis passes that will be applied to the AST.
     *
     * @param table
     * @return
     */
    private List<AnalysisVisitor> buildPasses(SymbolTable table) {
        return List.of(
            new KeywordAsIdentifierVisitor(),
            new VoidVariableVisitor(),
            new DuplicateVisitor(),
            new ObjectInstantiationVisitor(),
            new VarargsVisitor(),
            new UndeclaredVariable(),
            new TypeCheckingVisitor(),
            new MethodCheckingVisitor(),
            new MethodSignatureVisitor(),
            new ReturnVisitor(),
            new StaticMethodThisVisitor(),
            new StaticFieldAccessVisitor(),
            new ArrayCheckingVisitor(),
            new DuplicateMethodVisitor()
        );
    }

    @Override
    public JmmSemanticsResult buildSymbolTable(JmmParserResult parserResult) {
        JmmNode rootNode = parserResult.getRootNode();

        var duplicateMethodVisitor = new DuplicateMethodVisitor();
        List<Report> duplicateMethodReports = duplicateMethodVisitor.analyze(rootNode, null);
        
        if (!duplicateMethodReports.isEmpty()) {
            return new JmmSemanticsResult(parserResult, null, duplicateMethodReports);
        }

        var symbolTableBuilder = new JmmSymbolTableBuilder();
        SymbolTable table = symbolTableBuilder.build(rootNode);

        List<Report> reports = symbolTableBuilder.getReports();

        return new JmmSemanticsResult(parserResult, table, reports);
    }

    @Override
    public JmmSemanticsResult semanticAnalysis(JmmSemanticsResult semanticsResult) {
        var table = semanticsResult.getSymbolTable();
        var analysisVisitors = buildPasses(table);
        var rootNode = semanticsResult.getRootNode();
        var reports = new ArrayList<Report>();

        // Run all analysis passes
        for (var analysisVisitor : analysisVisitors) {
            try {
                var passReports = analysisVisitor.analyze(rootNode, table);
                
                var hasSymbolTableErrors = passReports.stream()
                        .anyMatch(report -> report.getType() == ReportType.ERROR);

                reports.addAll(passReports);

                // Return early in case of error report
                if (hasSymbolTableErrors) {
                    System.out.println("Found errors: " + reports);
                    return new JmmSemanticsResult(semanticsResult, reports);
                }

            } catch (Exception e) {
                reports.add(Report.newError(Stage.SEMANTIC,
                        -1,
                        -1,
                        "Problem while executing analysis pass '" + analysisVisitor.getClass() + "'",
                        e)
                );
                System.out.println("Exception: " + reports);
            }
        }

        return new JmmSemanticsResult(semanticsResult, reports);
    }
}
