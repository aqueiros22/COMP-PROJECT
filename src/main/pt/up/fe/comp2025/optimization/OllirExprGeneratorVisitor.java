package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.PreorderJmmVisitor;
import pt.up.fe.comp2025.ast.TypeUtils;

import static pt.up.fe.comp2025.ast.Kind.*;

/**
 * Generates OLLIR code from JmmNodes that are expressions.
 */
public class OllirExprGeneratorVisitor extends PreorderJmmVisitor<Void, OllirExprResult> {

    private static final String SPACE = " ";
    private static final String ASSIGN = ":=";
    private final String END_STMT = ";\n";

    private final SymbolTable table;

    private final TypeUtils types;
    private final OptUtils ollirTypes;


    public OllirExprGeneratorVisitor(SymbolTable table) {
        this.table = table;
        this.types = new TypeUtils(table);
        this.ollirTypes = new OptUtils(types);
    }


    @Override
    protected void buildVisitor() {
        addVisit("Var", this::visitVarRef);
        addVisit("BinaryExpr", this::visitBinExpr);
        addVisit("Integer", this::visitInteger);
        addVisit("Boolean", this::visitBoolean);
        addVisit("Length", this::visitLength);
        addVisit("ArrayAccess", this::visitArrayAccess);
        addVisit("NewIntArray", this::visitNewIntArray);
        addVisit("NewObject", this::visitNewObject);
        addVisit("MethodCall", this::visitMethodCall);
        addVisit("Not", this::visitNot);
        addVisit("Or", this::visitOr);
        addVisit("Paren", this::visitParen);
        addVisit("Array", this::visitArray);
        addVisit("This", this::visitThis);

        
        setDefaultVisit(this::defaultVisit);
    }


    private OllirExprResult visitInteger(JmmNode node, Void unused) {
        var intType = TypeUtils.newIntType();
        String ollirIntType = ollirTypes.toOllirType(intType);
        
        String value = node.hasAttribute("value") ? node.get("value") : 
                      (node.hasAttribute("val") ? node.get("val") : "0");
                      
        String code = value + "." + ollirIntType;
        return new OllirExprResult(code);
    }
    private OllirExprResult visitNewIntArray(JmmNode node, Void unused) {
        // 1) processar a expressão do tamanho
        OllirExprResult sizeRes = visit(node.getChild(0));
        // 2) criar um tmp onde guardar a nova array
        String tmp = ollirTypes.nextTemp();

        // 3) juntar a computação
        StringBuilder comp = new StringBuilder();
        comp.append(sizeRes.getComputation());
        comp.append(tmp)
                .append(".array.i32 :=.array.i32 new(array, ")
                .append(sizeRes.getCode())
                .append(").array.i32;\n");

        // 4) retornar o código e o nome do tmp
        return new OllirExprResult(tmp + ".array.i32", comp.toString());
    }


    private OllirExprResult visitBinExpr(JmmNode node, Void unused) {
        String op = node.get("op");
        
        // Special handling for logical AND
        if (op.equals("&&")) {
            return handleLogicalAnd(node);
        }
        
        // For other binary operations
        JmmNode leftNode = node.getChild(0);
        JmmNode rightNode = node.getChild(1);
        
        OllirExprResult leftResult = visit(leftNode);
        OllirExprResult rightResult = visit(rightNode);
        
        StringBuilder computation = new StringBuilder();
        computation.append(leftResult.getComputation());
        computation.append(rightResult.getComputation());
        
        // Determine the result type
        String resultType;
        if (op.equals("<") || op.equals("<=") || op.equals(">") || op.equals(">=") || op.equals("&&")) {
            resultType = "bool";
        } else {
            resultType = "i32"; // Default to i32 for arithmetic operations
        }
        
        // Generate a temporary variable for the result
        String tempVar = ollirTypes.nextTemp();
        
        computation.append(tempVar).append(".").append(resultType)
            .append(" :=.").append(resultType).append(" ")
            .append(leftResult.getCode()).append(" ")
            .append(getOllirOp(op)).append(".").append(resultType).append(" ")
            .append(rightResult.getCode()).append(";\n");
        
        return new OllirExprResult(tempVar + "." + resultType, computation.toString());
    }
    
    private OllirExprResult handleLogicalAnd(JmmNode node) {
        // Get left and right operands
        JmmNode leftNode = node.getChild(0);
        JmmNode rightNode = node.getChild(1);
        
        // Generate unique labels and temp variable
        String tempVar = "andTmp" + ollirTypes.nextUniqueId();
        String thenLabel = "then" + ollirTypes.nextUniqueId();
        String endifLabel = "endif" + ollirTypes.nextUniqueId();
        
        StringBuilder computation = new StringBuilder();
        
        // Visit left operand
        OllirExprResult leftResult = visit(leftNode);
        computation.append(leftResult.getComputation());
        
        // Short-circuit evaluation
        computation.append("if (").append(leftResult.getCode()).append(") goto ").append(thenLabel).append(";\n");
        computation.append(tempVar).append(".bool :=.bool 0.bool;\n");
        computation.append("goto ").append(endifLabel).append(";\n");
        computation.append(thenLabel).append(":\n\n");
        
        // Visit right operand
        OllirExprResult rightResult = visit(rightNode);
        computation.append(rightResult.getComputation());
        
        // Set result based on right operand
        computation.append(tempVar).append(".bool :=.bool ").append(rightResult.getCode()).append(";\n");
        computation.append(endifLabel).append(":\n");
        
        return new OllirExprResult(tempVar + ".bool", computation.toString());
    }

    private String getOllirOp(String op) {
        return switch (op) {
            case "+" -> "+";
            case "-" -> "-";
            case "*" -> "*";
            case "/" -> "/";
            case "<" -> "<";
            case "<=" -> "<=";
            case ">" -> ">";
            case ">=" -> ">=";
            case "&&" -> "&&";
            default -> op;
        };
    }

        private OllirExprResult visitVarRef(JmmNode node, Void unused) {
            String varName = node.get("name");
            // 1) tipo por omissão
            String typeString = "i32";

            // Special handling for 'this'
            if (varName.equals("this")) {
                return new OllirExprResult("this." + table.getClassName());
            }

            // 2) saber em que método estamos
            String methodName = getCurrentMethod(node);

            // 3) tentar variáveis locais (null‐safe)
            var locals = table.getLocalVariables(methodName);
            if (locals != null && !locals.isEmpty()) {
                for (var localVar : locals) {
                    if (localVar.getName().equals(varName)) {
                        typeString = ollirTypes.toOllirType(localVar.getType());
                        return new OllirExprResult(varName + "." + typeString);
                    }
                }
            }

            // 4) tentar parâmetros (null‐safe)
            var params = table.getParameters(methodName);
            if (params != null && !params.isEmpty()) {
                for (var param : params) {
                    if (param.getName().equals(varName)) {
                        typeString = ollirTypes.toOllirType(param.getType());
                        return new OllirExprResult(varName + "." + typeString);
                    }
                }
            }

            // 5) tentar campos da classe
            for (var field : table.getFields()) {
                if (field.getName().equals(varName)) {
                    typeString = ollirTypes.toOllirType(field.getType());
                    
                    // Generate a temporary variable for storing the field value
                    String tempVar = ollirTypes.nextTemp();
                    String computation = tempVar + "." + typeString + " :=." + typeString + 
                        " getfield(this." + table.getClassName() + ", " + varName + "." + typeString + ")." + typeString + ";\n";
                    
                    return new OllirExprResult(tempVar + "." + typeString, computation);
                }
            }

            // 6) fallback
            return new OllirExprResult(varName + "." + typeString);
        }

        /**
         * Sobe na árvore até encontrar o nó de declaração de método
         * (o Kind correto é METHOD_DECL.toString() == "MethodDecl").
         */
        private String getCurrentMethod(JmmNode node) {
            JmmNode curr = node;
            String methodKind = METHOD_DECL.toString(); // normalmente "MethodDecl"
            while (curr != null) {
                // Depura para veres o que vem aqui:
                System.out.println("[DEBUG getCurrentMethod] visiting kind = " + curr.getKind());
                if (curr.getKind().equals(methodKind)) {
                    String name = curr.get("name");
                    System.out.println("[DEBUG getCurrentMethod] found method = " + name);
                    return name;
                }
                curr = curr.getParent();
            }
            System.out.println("[DEBUG getCurrentMethod] nenhum método encontrado, a definir 'main'");
            return "main";
        }

    private OllirExprResult visitLength(JmmNode node, Void unused) {
        JmmNode arrayNode = node.getChild(0);
        
        // Visit array to get its OLLIR representation
        OllirExprResult arrayResult = visit(arrayNode);
        
        StringBuilder computation = new StringBuilder();
        computation.append(arrayResult.getComputation());
        
        // Generate a temporary variable for the length result
        String tempVar = ollirTypes.nextTemp();
        
        computation.append(tempVar).append(".i32")
            .append(" :=.i32 ")
            .append("arraylength(").append(arrayResult.getCode()).append(").i32")
            .append(";\n");
        
        return new OllirExprResult(tempVar + ".i32", computation.toString());
    }

    private OllirExprResult visitArrayAccess(JmmNode node, Void unused) {
        JmmNode arrayNode = node.getChild(0);
        JmmNode indexNode = node.getChild(1);
        
        // Visit array and index to get their OLLIR representations
        OllirExprResult arrayResult = visit(arrayNode);
        OllirExprResult indexResult = visit(indexNode);
        
        StringBuilder computation = new StringBuilder();
        computation.append(arrayResult.getComputation());
        computation.append(indexResult.getComputation());
        
        // Generate a temporary variable for the array access result
        String tempVar = ollirTypes.nextTemp();
        
        // Determine the element type (remove array part from array type)
        String arrayType = arrayResult.getCode();
        String elementType = "i32"; // Default to i32 for int arrays
        
        computation.append(tempVar).append(".").append(elementType)
            .append(" :=.").append(elementType).append(" ")
            .append(arrayResult.getCode()).append("[")
            .append(indexResult.getCode()).append("].")
            .append(elementType).append(";\n");
        
        return new OllirExprResult(tempVar + "." + elementType, computation.toString());
    }

    private OllirExprResult visitBoolean(JmmNode node, Void unused) {
        String value = node.get("value");
        // Convert "true" to 1 and "false" to 0 for OLLIR
        String boolValue = value.equals("true") ? "1" : "0";
        return new OllirExprResult(boolValue + ".bool", "");
    }

    private OllirExprResult visitNewObject(JmmNode node, Void unused) {
        String className = node.get("name");
        
        // Create a temporary variable for the new object
        String tempVar = ollirTypes.nextTemp();
        
        StringBuilder computation = new StringBuilder();
        
        // Create the object
        computation.append(tempVar).append(".").append(className)
            .append(" :=.").append(className)
            .append(" new(").append(className).append(").")
            .append(className).append(";\n");
        
        // Call the constructor
        computation.append("invokespecial(").append(tempVar).append(".")
            .append(className).append(", \"<init>\").V;\n");
        
        return new OllirExprResult(tempVar + "." + className, computation.toString());
    }

    private OllirExprResult visitMethodCall(JmmNode node, Void unused) {
        JmmNode objectNode = node.getChild(0);
        String methodName = node.get("name");
        
        // Process the object
        OllirExprResult objectResult = visit(objectNode);
        
        StringBuilder computation = new StringBuilder(objectResult.getComputation());
        
        // Check if this is a call to a varargs method
        boolean isVarargsMethod = false;
        String objectName = null;
        if (objectNode.getKind().equals("Var")) {
            objectName = objectNode.get("name");
            
            // Check if the method is in our class and has varargs
            if ((objectName.equals("this") || objectName.equals(table.getClassName()))
                    && table.getMethods().contains(methodName)) {
                var parameters = table.getParameters(methodName);
                if (!parameters.isEmpty() && parameters.get(parameters.size() - 1).getType().isArray()) {
                    isVarargsMethod = true;
                }
            }
        }
        
        // Determine if static or virtual call and get proper object reference
        boolean isStatic = false;
        String objectType = "V"; // Default to void
        String staticClassName = null;
        
        if (objectNode.getKind().equals("Var")) {
            String objName = objectNode.get("name");
            // Check if the object is an import (likely a static call)
            for (String importName : table.getImports()) {
                if (importName.contains(objName) || importName.endsWith(objName)) {
                    isStatic = true;
                    staticClassName = objName;
                    break;
                }
            }
            
            // If not static, try to determine the return type for methods of our class
            if (!isStatic && (objName.equals("this") || table.getClassName().equals(objName))) {
                // Try to determine return type from class methods
                for (String method : table.getMethods()) {
                    if (method.equals(methodName)) {
                        Type returnType = table.getReturnType(method);
                        objectType = ollirTypes.toOllirType(returnType);
                        break;
                    }
                }
            } else if (!isStatic && !table.getImports().contains(objName)) {
                // Try to determine return type from class methods
                for (String method : table.getMethods()) {
                    if (method.equals(methodName)) {
                        Type returnType = table.getReturnType(method);
                        objectType = ollirTypes.toOllirType(returnType);
                        break;
                    }
                }
            }
        } else {
            // For non-variable objects (like method calls, etc.)
            // Default to virtual call with the processed object
        }
        
        // For imported classes, infer void type if used as statement
        if (isStatic && node.getParent() != null && node.getParent().getKind().equals("ExprStmt")) {
            objectType = "V"; // Assume void for statement-level calls to imported methods
        }
        
        // Fix the object reference for different types of objects
        String modifiedObjectCode = objectResult.getCode();
        if (objectNode.getKind().equals("Var")) {
            String objName = objectNode.get("name");
            if (objName.equals("this")) {
                modifiedObjectCode = "this." + table.getClassName();
            }
        }
        
        // For varargs methods, we need to create an array with the arguments
        if (isVarargsMethod) {
            int paramCount = node.getNumChildren() - 1; // Exclude the object reference
            int fixedParamCount = table.getParameters(methodName).size() - 1; // All except the last varargs parameter
            
            // Get the type of the varargs parameter
            Type varargsType = table.getParameters(methodName).get(fixedParamCount).getType();
            String elementType = varargsType.getName(); // This is the base type (without the array part)
            String ollirElementType = ollirTypes.toOllirType(new Type(elementType, false));
            
            // For calls with varargs, we need to pass all the vararg parameters in an array
            int varargsCount = paramCount - fixedParamCount;
            
            // Create a temporary array for the varargs parameters
            String tempArrayVar = ollirTypes.nextTemp();
            computation.append(tempArrayVar).append(".array.").append(ollirElementType)
                     .append(" :=.array.").append(ollirElementType)
                     .append(" new(array, ").append(varargsCount).append(".i32).array.")
                     .append(ollirElementType).append(";\n");
            
            // Process the varargs arguments and add them to the array
            for (int i = 0; i < varargsCount; i++) {
                JmmNode argNode = node.getChild(i + fixedParamCount + 1);
                OllirExprResult argResult = visit(argNode);
                computation.append(argResult.getComputation());
                
                // Store the argument in the array
                computation.append(tempArrayVar).append(".array.").append(ollirElementType)
                          .append("[").append(i).append(".i32].").append(ollirElementType)
                          .append(" :=.").append(ollirElementType).append(" ")
                          .append(argResult.getCode()).append(";\n");
            }
            
            // Build the argument string (fixed parameters + array for varargs)
            StringBuilder argsCode = new StringBuilder();
            
            // Add fixed parameters first
            for (int i = 1; i <= fixedParamCount; i++) {
                if (i < node.getNumChildren()) {
                    OllirExprResult argResult = visit(node.getChild(i));
                    computation.append(argResult.getComputation());
                    
                    if (i > 1) {
                        argsCode.append(", ");
                    }
                    argsCode.append(argResult.getCode());
                }
            }
            
            // Add the array as the last parameter
            if (fixedParamCount > 0 && varargsCount > 0) {
                argsCode.append(", ");
            }
            argsCode.append(tempArrayVar).append(".array.").append(ollirElementType);
            
            // Build the method call
            String invokeType = isStatic ? "invokestatic" : "invokevirtual";
            String objectRef = isStatic ? staticClassName : modifiedObjectCode;
            String callInstruction = invokeType + "(" + objectRef + ", \"" + methodName + "\"";
            
            // Add the arguments
            callInstruction += ", " + argsCode.toString();
            callInstruction += ")." + objectType;
            
            // For ExprStmt, return just the call without assignment
            if (node.getParent() != null && node.getParent().getKind().equals("ExprStmt")) {
                computation.append(invokeType).append("(")
                    .append(objectRef)
                    .append(", \"").append(methodName).append("\"");
                
                // Add arguments
                computation.append(", ").append(argsCode);
                
                computation.append(").").append(objectType).append(";\n");
                
                return new OllirExprResult(callInstruction, computation.toString());
            }
            
            // Otherwise create a temp variable for the result
            String tempVar = ollirTypes.nextTemp();
            
            computation.append(tempVar).append(".").append(objectType)
                .append(" :=.").append(objectType).append(" ")
                .append(callInstruction).append(";\n");
            
            return new OllirExprResult(tempVar + "." + objectType, computation.toString());
        }
        
        // Normal case (non-varargs method)
        // Process the arguments if any
        StringBuilder argsCode = new StringBuilder();
        for (int i = 1; i < node.getNumChildren(); i++) {
            OllirExprResult argResult = visit(node.getChild(i));
            computation.append(argResult.getComputation());
            
            if (i > 1) {
                argsCode.append(", ");
            }
            argsCode.append(argResult.getCode());
        }
        
        // Build the method call
        String invokeType = isStatic ? "invokestatic" : "invokevirtual";
        String objectRef = isStatic ? staticClassName : modifiedObjectCode;
        String callInstruction = invokeType + "(" + objectRef + ", \"" + methodName + "\"";
        
        // Add arguments
        if (node.getNumChildren() > 1) {
            callInstruction += ", " + argsCode;
        }
        
        callInstruction += ")." + objectType;
        
        // For ExprStmt, return just the call without assignment
        if (node.getParent() != null && node.getParent().getKind().equals("ExprStmt")) {
            computation.append(invokeType).append("(")
                .append(objectRef)
                .append(", \"").append(methodName).append("\"");
            
            // Add arguments
            if (node.getNumChildren() > 1) {
                computation.append(", ").append(argsCode);
            }
            
            computation.append(").").append(objectType).append(";\n");
            
            return new OllirExprResult(callInstruction, computation.toString());
        }
        
        // Otherwise create a temp variable for the result
        String tempVar = ollirTypes.nextTemp();
        
        computation.append(tempVar).append(".").append(objectType)
            .append(" :=.").append(objectType).append(" ")
            .append(callInstruction).append(";\n");
        
        return new OllirExprResult(tempVar + "." + objectType, computation.toString());
    }

    private OllirExprResult visitNot(JmmNode node, Void unused) {
        // Visit the operand
        OllirExprResult operandResult = visit(node.getChild(0));
        
        StringBuilder computation = new StringBuilder();
        computation.append(operandResult.getComputation());
        
        // Generate a temporary variable for the NOT result
        String tempVar = ollirTypes.nextTemp();
        
        // Generate NOT operation using OLLIR unary NOT syntax
        computation.append(tempVar).append(".bool")
            .append(" :=.bool !.bool ")
            .append(operandResult.getCode())
            .append(";\n");
        
        return new OllirExprResult(tempVar + ".bool", computation.toString());
    }

    private OllirExprResult visitOr(JmmNode node, Void unused) {
        // OR operation with short-circuit evaluation
        JmmNode leftNode = node.getChild(0);
        JmmNode rightNode = node.getChild(1);
        
        // Generate unique labels and temp variable
        String tempVar = "orTmp" + ollirTypes.nextUniqueId();
        String thenLabel = "then" + ollirTypes.nextUniqueId();
        String endifLabel = "endif" + ollirTypes.nextUniqueId();
        
        StringBuilder computation = new StringBuilder();
        
        // Visit left operand
        OllirExprResult leftResult = visit(leftNode);
        computation.append(leftResult.getComputation());
        
        // Short-circuit evaluation: if left is true, result is true
        computation.append("if (").append(leftResult.getCode()).append(") goto ").append(thenLabel).append(";\n");
        
        // If left is false, evaluate right operand
        OllirExprResult rightResult = visit(rightNode);
        computation.append(rightResult.getComputation());
        
        // Set result based on right operand
        computation.append(tempVar).append(".bool :=.bool ").append(rightResult.getCode()).append(";\n");
        computation.append("goto ").append(endifLabel).append(";\n");
        
        // If left was true, set result to true
        computation.append(thenLabel).append(":\n");
        computation.append(tempVar).append(".bool :=.bool 1.bool;\n");
        computation.append(endifLabel).append(":\n");
        
        return new OllirExprResult(tempVar + ".bool", computation.toString());
    }

    private OllirExprResult visitParen(JmmNode node, Void unused) {
        // Parentheses just return the result of their child expression
        return visit(node.getChild(0));
    }

    private OllirExprResult visitArray(JmmNode node, Void unused) {
        // Array literal [expr1, expr2, ...]
        int size = node.getNumChildren();
        
        // Create a temporary array
        String tempArrayVar = ollirTypes.nextTemp();
        StringBuilder computation = new StringBuilder();
        
        // Create array with the appropriate size
        computation.append(tempArrayVar).append(".array.i32")
                   .append(" :=.array.i32 new(array, ").append(size).append(".i32).array.i32;\n");
        
        // Fill the array with elements
        for (int i = 0; i < size; i++) {
            OllirExprResult elementResult = visit(node.getChild(i));
            computation.append(elementResult.getComputation());
            
            // Store element in array
            computation.append(tempArrayVar).append(".array.i32[").append(i).append(".i32].i32")
                      .append(" :=.i32 ").append(elementResult.getCode()).append(";\n");
        }
        
        return new OllirExprResult(tempArrayVar + ".array.i32", computation.toString());
    }

    private OllirExprResult visitThis(JmmNode node, Void unused) {
        // 'this' reference
        return new OllirExprResult("this." + table.getClassName());
    }

    /**
     * Default visitor. Visits every child node and return an empty result.
     * This prevents NullPointerException when encountering unhandled node types.
     *
     * @param node
     * @param unused
     * @return
     */
    private OllirExprResult defaultVisit(JmmNode node, Void unused) {
        System.out.println("Using default visitor for node of kind: " + node.getKind());

        if (node.getKind().equals("IntLiteral") || 
            node.getKind().equals("INTEGER") || 
            node.getKind().equals("Integer")) {
            
            return visitInteger(node, unused);
        }

        for (var child : node.getChildren()) {
            visit(child);
        }

        return OllirExprResult.EMPTY;
    }
}
