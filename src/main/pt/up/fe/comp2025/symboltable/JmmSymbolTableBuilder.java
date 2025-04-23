    package pt.up.fe.comp2025.symboltable;

    import pt.up.fe.comp.jmm.analysis.table.Symbol;
    import pt.up.fe.comp.jmm.analysis.table.Type;
    import pt.up.fe.comp.jmm.ast.JmmNode;
    import pt.up.fe.comp.jmm.report.Report;
    import pt.up.fe.comp.jmm.report.Stage;
    import pt.up.fe.comp2025.ast.Kind;
    import pt.up.fe.comp2025.ast.TypeUtils;
    import pt.up.fe.comp2025.optimization.ConstantPropagation;
    import pt.up.fe.specs.util.SpecsCheck;

    import java.util.*;

    import static pt.up.fe.comp2025.ast.Kind.*;

    public class JmmSymbolTableBuilder {

        // In case we want to already check for some semantic errors during symbol table building.
        private List<Report> reports;

        public List<Report> getReports() {
            return reports;
        }

        private static Report newError(JmmNode node, String message) {
            int line = (node != null) ? node.getLine() : -1; // Use -1 or another default value for missing line
            int column = (node != null) ? node.getColumn() : -1; // Use -1 or another default value for missing column
            return Report.newError(Stage.SEMANTIC, line, column, message, null);
        }


        public JmmSymbolTable build(JmmNode root) {
            reports = new ArrayList<>();

            var imports = buildImports(root);
            JmmNode classDecl = root.getChildren().stream()
                    .filter(Kind.CLASS_DECL::check)
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Expected a class declaration, but none was found."));
            System.out.println(root.toTree());
            String className = classDecl.get("name");
            String superClass = classDecl.hasAttribute("superClass") ? classDecl.get("superClass") : null;

            var fields = buildFields(classDecl);
            var params = buildParams(classDecl);
            var locals = buildLocals(classDecl);
            var methods = buildMethods(classDecl);
            var returnTypes = buildReturnTypes(classDecl);

            validateIdentifiers(fields, methods, params, imports);
            System.out.println("Symbol Table: " + new JmmSymbolTable(imports, className, superClass, fields, methods, returnTypes, params, locals));


            new ConstantPropagation().visit(root);
            System.out.println("AST após a otimização de propagação de constantes:");
            System.out.println(root.toTree()); // Exibe a árvore depois da otimização
            return new JmmSymbolTable(imports, className, superClass, fields, methods, returnTypes, params, locals);
        }

        private void validateIdentifiers(List<Symbol> fields, List<String> methods, Map<String, List<Symbol>> params, List<String> imports) {
            // Validate fields
            Set<String> fieldNames = new HashSet<>();
            for (var field : fields) {
                String fieldName = field.getName();
                if (fieldName == null || !fieldNames.add(fieldName)) {
                    reports.add(newError(null, "Duplicate or invalid field declaration: " + fieldName));
                }
            }

            // Validate methods
            Set<String> methodNames = new HashSet<>();
            for (var method : methods) {
                if (method == null || !methodNames.add(method)) {
                    reports.add(newError(null, "Duplicate or invalid method declaration: " + method));
                }
            }

            // Validate parameters
            for (var entry : params.entrySet()) {
                String methodName = entry.getKey();
                Set<String> paramNames = new HashSet<>();
                for (var param : entry.getValue()) {
                    String paramName = param.getName();
                    if (paramName == null || !paramNames.add(paramName)) {
                        reports.add(newError(null, "Duplicate or invalid parameter in method " + methodName + ": " + paramName));
                    }
                }
            }

            // Validate imports
            Set<String> importSet = new HashSet<>();
            for (var imp : imports) {
                if (imp == null || !importSet.add(imp)) {
                    reports.add(newError(null, "Duplicate or invalid import: " + imp));
                }
            }
        }

        private List<Symbol> buildFields(JmmNode classDecl) {
            List<Symbol> fields = new ArrayList<>();

            for (var field : classDecl.getChildren(VAR_DECL)) {
                Type type = TypeUtils.convertType(field.getChild(0));
                String name = field.get("name");
                fields.add(new Symbol(type, name));
            }

            return fields;
        }



        private Map<String, Type> buildReturnTypes(JmmNode classDecl) {
            Map<String, Type> map = new HashMap<>();

            for (var method : classDecl.getChildren(METHOD_DECL)) {
                var name = method.get("name");
                if (method.getChildren().size() > 0) {
                    var returnType = TypeUtils.convertType(method.getChild(0));
                    map.put(name, returnType);
                } else {
                    map.put(name, new Type("void", false));
                }
            }

            return map;
        }


        private Map<String, List<Symbol>> buildParams(JmmNode classDecl) {
            Map<String, List<Symbol>> map = new HashMap<>();

            for (var method : classDecl.getChildren(METHOD_DECL)) {
                var name = method.get("name");
                var params = method.getChildren(PARAM).stream()
                        .map(param -> {
                            Type type = TypeUtils.convertType(param.getChild(0));
                            String paramName = param.get("name");
                            return new Symbol(type, paramName);
                        })
                        .toList();
                map.put(name, params);
            }

            return map;
        }


        private Map<String, List<Symbol>> buildLocals(JmmNode classDecl) {
            var map = new HashMap<String, List<Symbol>>();

            for (var method : classDecl.getChildren(METHOD_DECL)) {
                var name = method.get("name");
                var locals = method.getChildren(VAR_DECL).stream()
                        .map(varDecl -> new Symbol(TypeUtils.convertType(varDecl.getChild(0)), varDecl.get("name")))
                        .toList();
                map.put(name, locals);
            }

            return map;
        }

        private List<String> buildMethods(JmmNode classDecl) {

            var methods = classDecl.getChildren(METHOD_DECL).stream()
                    .map(method -> method.get("name"))
                    .toList();

            return methods;
        }

        private List<String> buildImports(JmmNode root) {
            List<String> imports = new ArrayList<>();

            for (var importNode : root.getChildren(IMPORT_DECL)) {
                imports.add(importNode.get("name"));
            }

            return imports;
        }
    }
