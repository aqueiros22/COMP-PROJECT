package pt.up.fe.comp2025.backend;

import org.specs.comp.ollir.ClassUnit;
import org.specs.comp.ollir.LiteralElement;
import org.specs.comp.ollir.Method;
import org.specs.comp.ollir.Operand;
import org.specs.comp.ollir.inst.AssignInstruction;
import org.specs.comp.ollir.inst.BinaryOpInstruction;
import org.specs.comp.ollir.inst.ReturnInstruction;
import org.specs.comp.ollir.inst.SingleOpInstruction;
import org.specs.comp.ollir.tree.TreeNode;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.specs.util.classmap.FunctionClassMap;
import pt.up.fe.specs.util.exceptions.NotImplementedException;
import pt.up.fe.specs.util.utilities.StringLines;
import org.specs.comp.ollir.inst.PutFieldInstruction;
import org.specs.comp.ollir.inst.GetFieldInstruction;
import org.specs.comp.ollir.inst.NewInstruction;
import org.specs.comp.ollir.inst.InvokeSpecialInstruction;
import org.specs.comp.ollir.inst.InvokeVirtualInstruction;
import org.specs.comp.ollir.inst.InvokeStaticInstruction;
import org.specs.comp.ollir.inst.CallInstruction;
import org.specs.comp.ollir.OperationType;
import org.specs.comp.ollir.inst.CondBranchInstruction;
import org.specs.comp.ollir.inst.GotoInstruction;
import org.specs.comp.ollir.inst.UnaryOpInstruction;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Generates Jasmin code from an OllirResult.
 * <p>
 * One JasminGenerator instance per OllirResult.
 */
public class JasminGenerator {

    private static final String NL = "\n";
    private static final String TAB = "   ";

    private final OllirResult ollirResult;

    List<Report> reports;

    String code;

    Method currentMethod;

    private final JasminUtils types;

    private final FunctionClassMap<TreeNode, String> generators;

    // Track label counters for control flow
    private int labelCounter = 0;

    public JasminGenerator(OllirResult ollirResult) {
        this.ollirResult = ollirResult;

        reports = new ArrayList<>();
        code = null;
        currentMethod = null;

        types = new JasminUtils(ollirResult);

        this.generators = new FunctionClassMap<>();
        generators.put(ClassUnit.class, this::generateClassUnit);
        generators.put(Method.class, this::generateMethod);
        generators.put(AssignInstruction.class, this::generateAssign);
        generators.put(SingleOpInstruction.class, this::generateSingleOp);
        generators.put(LiteralElement.class, this::generateLiteral);
        generators.put(Operand.class, this::generateOperand);
        generators.put(BinaryOpInstruction.class, this::generateBinaryOp);
        generators.put(ReturnInstruction.class, this::generateReturn);
        generators.put(PutFieldInstruction.class, this::generatePutField);
        generators.put(GetFieldInstruction.class, this::generateGetField);
        generators.put(NewInstruction.class, this::generateNew);
        generators.put(InvokeSpecialInstruction.class, this::generateInvokeSpecial);
        generators.put(InvokeVirtualInstruction.class, this::generateInvokeVirtual);
        generators.put(InvokeStaticInstruction.class, this::generateInvokeStatic);
        generators.put(CallInstruction.class, this::generateCall);
        generators.put(CondBranchInstruction.class, this::generateCondBranch);
        generators.put(GotoInstruction.class, this::generateGoto);
        generators.put(UnaryOpInstruction.class, this::generateUnaryOp);
    }

    private String apply(TreeNode node) {
        var code = new StringBuilder();

        // Print the corresponding OLLIR code as a comment
        //code.append("; ").append(node).append(NL);

        code.append(generators.apply(node));

        return code.toString();
    }


    public List<Report> getReports() {
        return reports;
    }

    public String build() {

        // This way, build is idempotent
        if (code == null) {
            code = apply(ollirResult.getOllirClass());
        }

        return code;
    }


    private String generateClassUnit(ClassUnit classUnit) {

        var code = new StringBuilder();

        // generate class name
        var className = ollirResult.getOllirClass().getClassName();
        code.append(".class ").append(className).append(NL).append(NL);

        // TODO: When you support 'extends', this must be updated
        var fullSuperClass = "java/lang/Object";

        code.append(".super ").append(fullSuperClass).append(NL);

        // generate a single constructor method
        var defaultConstructor = """
                ;default constructor
                .method public <init>()V
                    aload_0
                    invokespecial %s/<init>()V
                    return
                .end method
                """.formatted(fullSuperClass);
        code.append(defaultConstructor);

        // generate code for all other methods
        for (var method : ollirResult.getOllirClass().getMethods()) {

            // Ignore constructor, since there is always one constructor
            // that receives no arguments, and has been already added
            // previously
            if (method.isConstructMethod()) {
                continue;
            }

            code.append(apply(method));
        }

        return code.toString();
    }


    private String generateMethod(Method method) {
        //System.out.println("STARTING METHOD " + method.getMethodName());
        // set method
        currentMethod = method;

        var code = new StringBuilder();

        // calculate modifier
        var modifier = types.getModifier(method.getMethodAccessModifier());

        var methodName = method.getMethodName();

        // TODO: Hardcoded param types and return type, needs to be expanded
        var params = "I";
        var returnType = "I";

        code.append("\n.method ").append(modifier)
                .append(methodName)
                .append("(" + params + ")" + returnType).append(NL);

        // Add limits
        code.append(TAB).append(".limit stack 99").append(NL);
        code.append(TAB).append(".limit locals 99").append(NL);

        for (var inst : method.getInstructions()) {
            var instCode = StringLines.getLines(apply(inst)).stream()
                    .collect(Collectors.joining(NL + TAB, TAB, NL));

            code.append(instCode);
        }

        code.append(".end method\n");

        // unset method
        currentMethod = null;
        //System.out.println("ENDING METHOD " + method.getMethodName());
        return code.toString();
    }

    private String generateAssign(AssignInstruction assign) {
        var code = new StringBuilder();

        // generate code for loading what's on the right
        code.append(apply(assign.getRhs()));

        // store value in the stack in destination
        var lhs = assign.getDest();

        if (!(lhs instanceof Operand)) {
            throw new NotImplementedException(lhs.getClass());
        }

        var operand = (Operand) lhs;

        // get register
        var reg = currentMethod.getVarTable().get(operand.getName());


        // TODO: Hardcoded for int type, needs to be expanded
        code.append("istore ").append(reg.getVirtualReg()).append(NL);

        return code.toString();
    }

    private String generateSingleOp(SingleOpInstruction singleOp) {
        return apply(singleOp.getSingleOperand());
    }

    private String generateLiteral(LiteralElement literal) {
        // Check if this is a boolean literal
        String literalStr = literal.getLiteral();
        if (literalStr.equals("true") || literalStr.equals("1.bool")) {
            return "iconst_1" + NL;
        } else if (literalStr.equals("false") || literalStr.equals("0.bool")) {
            return "iconst_0" + NL;
        } else {
            // For integers between -1 and 5, use iconst instructions
            try {
                int value = Integer.parseInt(literalStr);
                if (value >= -1 && value <= 5) {
                    return "iconst_" + (value < 0 ? "m1" : value) + NL;
                } else if (value >= -128 && value <= 127) {
                    return "bipush " + value + NL;
                } else if (value >= -32768 && value <= 32767) {
                    return "sipush " + value + NL;
                }
            } catch (NumberFormatException e) {
                // Not a simple integer, continue with ldc
            }
            
            return "ldc " + literalStr + NL;
        }
    }

    private String generateOperand(Operand operand) {
        // get register
        var reg = currentMethod.getVarTable().get(operand.getName());

        // TODO: Support other types beyond int
        return "iload " + reg.getVirtualReg() + NL;
    }

    private String generateBinaryOp(BinaryOpInstruction binaryOp) {
        var code = new StringBuilder();

        // load values on the left and on the right
        code.append(apply(binaryOp.getLeftOperand()));
        code.append(apply(binaryOp.getRightOperand()));

        // Determine prefix based on operation type
        var typePrefix = "i"; // Default to int operations
        
        // apply operation
        var op = switch (binaryOp.getOperation().getOpType()) {
            case ADD -> "add";
            case SUB -> "sub";
            case MUL -> "mul";
            case DIV -> "div";
            case LTH -> {
                // For less than comparison, use if_icmplt
                String elseLabel = "COMPARISON_FALSE_" + (labelCounter++);
                String endLabel = "COMPARISON_END_" + (labelCounter++);
                code.append("if_icmplt " + elseLabel + NL);
                code.append("iconst_0" + NL);
                code.append("goto " + endLabel + NL);
                code.append(elseLabel + ":" + NL);
                code.append("iconst_1" + NL);
                code.append(endLabel + ":" + NL);
                yield null; // We've already handled this case
            }
            case GTH -> {
                // For greater than comparison
                String elseLabel = "COMPARISON_FALSE_" + (labelCounter++);
                String endLabel = "COMPARISON_END_" + (labelCounter++);
                code.append("if_icmpgt " + elseLabel + NL);
                code.append("iconst_0" + NL);
                code.append("goto " + endLabel + NL);
                code.append(elseLabel + ":" + NL);
                code.append("iconst_1" + NL);
                code.append(endLabel + ":" + NL);
                yield null;
            }
            case GTE -> {
                // For greater than or equal comparison
                String elseLabel = "COMPARISON_FALSE_" + (labelCounter++);
                String endLabel = "COMPARISON_END_" + (labelCounter++);
                code.append("if_icmpge " + elseLabel + NL);
                code.append("iconst_0" + NL);
                code.append("goto " + endLabel + NL);
                code.append(elseLabel + ":" + NL);
                code.append("iconst_1" + NL);
                code.append(endLabel + ":" + NL);
                yield null;
            }
            case LTE -> {
                // For less than or equal comparison
                String elseLabel = "COMPARISON_FALSE_" + (labelCounter++);
                String endLabel = "COMPARISON_END_" + (labelCounter++);
                code.append("if_icmple " + elseLabel + NL);
                code.append("iconst_0" + NL);
                code.append("goto " + endLabel + NL);
                code.append(elseLabel + ":" + NL);
                code.append("iconst_1" + NL);
                code.append(endLabel + ":" + NL);
                yield null;
            }
            case ANDB -> {
                // For logical AND (in JVM this is just multiplication for booleans)
                yield "and";
            }
            case ORB -> {
                // For logical OR
                yield "or";
            }
            case EQ -> {
                // For equality comparison
                String elseLabel = "COMPARISON_FALSE_" + (labelCounter++);
                String endLabel = "COMPARISON_END_" + (labelCounter++);
                code.append("if_icmpeq " + elseLabel + NL);
                code.append("iconst_0" + NL);
                code.append("goto " + endLabel + NL);
                code.append(elseLabel + ":" + NL);
                code.append("iconst_1" + NL);
                code.append(endLabel + ":" + NL);
                yield null;
            }
            case NEQ -> {
                // For inequality comparison
                String elseLabel = "COMPARISON_FALSE_" + (labelCounter++);
                String endLabel = "COMPARISON_END_" + (labelCounter++);
                code.append("if_icmpne " + elseLabel + NL);
                code.append("iconst_0" + NL);
                code.append("goto " + endLabel + NL);
                code.append(elseLabel + ":" + NL);
                code.append("iconst_1" + NL);
                code.append(endLabel + ":" + NL);
                yield null;
            }
            default -> throw new NotImplementedException(binaryOp.getOperation().getOpType());
        };

        // Only append the operation code if we haven't already handled it in the switch
        if (op != null) {
            code.append(typePrefix + op).append(NL);
        }

        return code.toString();
    }

    private String generateUnaryOp(UnaryOpInstruction unaryOp) {
        var code = new StringBuilder();
        
        // Load the operand
        code.append(apply(unaryOp.getOperand()));
        
        // Apply the unary operation
        OperationType opType = unaryOp.getOperation().getOpType();
        
        switch (opType) {
            case NOTB:
                // Boolean NOT: XOR with 1 gives the inverse
                code.append("iconst_1").append(NL);
                code.append("ixor").append(NL);
                break;
            default:
                throw new NotImplementedException(opType);
        }
        
        return code.toString();
    }

    private String generateReturn(ReturnInstruction returnInst) {
        var code = new StringBuilder();

        // Check if there's an operand to be returned
        if (returnInst.hasReturnValue()) {
            // Load the return value onto the stack
            code.append(apply(returnInst.getOperand().get()));
        }

        // TODO: Need to determine the return type
        // For now, hardcoded to int return
        if (returnInst.hasReturnValue()) {
            code.append("ireturn").append(NL);
        } else {
            code.append("return").append(NL);
        }

        return code.toString();
    }

    private String generateCondBranch(CondBranchInstruction condBranch) {
        var code = new StringBuilder();
        
        // Load the condition value
        code.append(apply(condBranch.getCondition()));
        
        // In Jasmin, we need to test if condition is true (non-zero)
        code.append("ifne ").append(condBranch.getLabel()).append(NL);
        
        return code.toString();
    }
    
    private String generateGoto(GotoInstruction gotoInst) {
        return "goto " + gotoInst.getLabel() + NL;
    }

    private String generatePutField(PutFieldInstruction putField) {
        var code = new StringBuilder();

        // Load the object reference (usually 'this' for fields of the current class)
        code.append(apply(putField.getOperands().get(0)));

        // Load the value to be stored in the field
        code.append(apply(putField.getOperands().get(1)));

        // Get field name and type
        var fieldName = putField.getField().getName();
        var className = ollirResult.getOllirClass().getClassName();

        // TODO: Use JasminUtils to get the correct type descriptor
        // For now, hardcode to int
        var fieldType = "I";

        code.append("putfield ")
            .append(className)
            .append("/")
            .append(fieldName)
            .append(" ")
            .append(fieldType)
            .append(NL);

        return code.toString();
    }

    private String generateGetField(GetFieldInstruction getField) {
        var code = new StringBuilder();

        // Load the object reference (usually 'this' for fields of the current class)
        code.append(apply(getField.getOperands().get(0)));

        // Get field name and type
        var fieldName = getField.getField().getName();
        var className = ollirResult.getOllirClass().getClassName();

        // TODO: Use JasminUtils to get the correct type descriptor
        // For now, hardcode to int
        var fieldType = "I";

        code.append("getfield ")
            .append(className)
            .append("/")
            .append(fieldName)
            .append(" ")
            .append(fieldType)
            .append(NL);

        return code.toString();
    }

    private String generateNew(NewInstruction newInst) {
        var code = new StringBuilder();

        // Get the name of the class to instantiate
        var className = ollirResult.getOllirClass().getClassName();

        code.append("new ")
            .append(className)
            .append(NL)
            .append("dup")
            .append(NL);

        return code.toString();
    }

    private String generateInvokeSpecial(InvokeSpecialInstruction inst) {
        return generateInvoke(inst, "invokespecial");
    }

    private String generateInvokeVirtual(InvokeVirtualInstruction inst) {
        return generateInvoke(inst, "invokevirtual");
    }

    private String generateInvokeStatic(InvokeStaticInstruction inst) {
        return generateInvoke(inst, "invokestatic");
    }

    private String generateCall(CallInstruction inst) {
        // fallback for unknown call types
        return generateInvoke(inst, "invokevirtual");
    }

    private String generateInvoke(CallInstruction inst, String jasminInstr) {
        var code = new StringBuilder();

        // Load all arguments onto the stack
        for (var arg : inst.getArguments()) {
            code.append(apply(arg));
        }

        // Build method signature
        String className;
        if (inst.getCaller() != null && inst.getCaller().getType() != null) {
            // Try to get the class name from the type
            className = inst.getCaller().getType().toString();
            // Remove leading 'class ' if present
            if (className.startsWith("class ")) {
                className = className.substring(6);
            }
        } else {
            className = ollirResult.getOllirClass().getClassName();
        }

        String methodName;
        if (inst.getMethodName() instanceof LiteralElement) {
            methodName = ((LiteralElement) inst.getMethodName()).getLiteral();
        } else {
            methodName = inst.getMethodName().toString();
        }

        StringBuilder params = new StringBuilder();
        for (var arg : inst.getArguments()) {
            // TODO: Use JasminUtils to get the correct type descriptor
            params.append("I"); // hardcoded for int
        }
        String returnType = "I"; // hardcoded for int

        code.append(jasminInstr)
            .append(" ")
            .append(className)
            .append("/")
            .append(methodName)
            .append("(")
            .append(params)
            .append(")")
            .append(returnType)
            .append(NL);

        return code.toString();
    }
}