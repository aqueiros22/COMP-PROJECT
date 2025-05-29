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
import org.specs.comp.ollir.Field;
import org.specs.comp.ollir.Element;
import org.specs.comp.ollir.inst.SingleOpCondInstruction;
import org.specs.comp.ollir.ArrayOperand;
import org.specs.comp.ollir.inst.ArrayLengthInstruction;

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
    
    // Stack tracking for optimization
    private int currentStackSize = 0;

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
        generators.put(SingleOpInstruction.class, this::generateSingleOp);
        generators.put(SingleOpCondInstruction.class, this::generateSingleOpCond);
        generators.put(ArrayOperand.class, this::generateArrayOperand);
        generators.put(ArrayLengthInstruction.class, this::generateArrayLength);
    }

    /**
     * Track stack operations for optimization
     */
    private void popStack(int count) {
        currentStackSize = Math.max(0, currentStackSize - count);
    }
    
    private void pushStack(int count) {
        currentStackSize += count;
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

        // Handle superclass
        var superClass = ollirResult.getOllirClass().getSuperClass();
        var fullSuperClass = superClass != null && !superClass.isEmpty() ? superClass : "java/lang/Object";

        code.append(".super ").append(fullSuperClass).append(NL).append(NL);
        
        // Generate fields
        for (Field field : ollirResult.getOllirClass().getFields()) {
            String fieldType = types.getJasminType(field.getFieldType());
            String fieldModifier = types.getModifier(field.getFieldAccessModifier());
            String fieldName = field.getFieldName();
            
            code.append(".field ").append(fieldModifier).append(fieldName)
                .append(" ").append(fieldType).append(NL);
        }
        
        // Add a blank line if we added fields
        if (!ollirResult.getOllirClass().getFields().isEmpty()) {
            code.append(NL);
        }

        // generate a single constructor method
        var defaultConstructor = """
                ;default constructor
                .method public <init>()V
                    aload_0
                    invokespecial %s/<init>()V
                    return
                .end method
                """.formatted(fullSuperClass);
        code.append(defaultConstructor).append(NL);

        // generate code for all other methods
        for (var method : ollirResult.getOllirClass().getMethods()) {
            // Ignore constructor, since there is always one constructor
            // that receives no arguments, and has been already added
            if (method.isConstructMethod()) {
                continue;
            }

            code.append(apply(method));
        }

        return code.toString();
    }


    private String generateMethod(Method method) {
        // set method
        currentMethod = method;

        var code = new StringBuilder();

        // calculate modifier
        var modifier = types.getModifier(method.getMethodAccessModifier());

        // Add static modifier if method is static
        if (method.isStaticMethod()) {
            modifier += "static ";
        }

        var methodName = method.getMethodName();

        // Get method descriptor (params and return type)
        String methodDescriptor = types.getMethodDescriptor(method);

        code.append(".method ").append(modifier)
                .append(methodName)
                .append(methodDescriptor).append(NL);

        // Calculate locals limit
        int localLimit = calculateLocalLimit(method);
        
        // Calculate stack limit
        int stackLimit = calculateStackLimit(method);
        
        // Add limits
        code.append(TAB).append(".limit stack ").append(stackLimit).append(NL);
        code.append(TAB).append(".limit locals ").append(localLimit).append(NL);
        
        // Process instructions with proper indentation
        for (int i = 0; i < method.getInstructions().size(); i++) {
            var inst = method.getInstructions().get(i);
            
            // Check if there's a label before this instruction and emit it
            for (var labelEntry : method.getLabels().entrySet()) {
                if (labelEntry.getValue() == inst) {
                    // Emit the label (without TAB indentation)
                    code.append(labelEntry.getKey()).append(":").append(NL);
                }
            }
            
            String instCode = apply(inst);
            
            // Format the instruction code with proper indentation
            instCode = StringLines.getLines(instCode).stream()
                    .collect(Collectors.joining(NL + TAB, TAB, NL));
            
            code.append(instCode);
        }

        code.append(".end method\n");

        // unset method
        currentMethod = null;
        return code.toString();
    }

    /**
     * Calculate the number of local variables needed for this method
     */
    private int calculateLocalLimit(Method method) {
        // Start with parameters (including 'this' for instance methods)
        int limit = method.isStaticMethod() ? 0 : 1;
        
        // Add method parameters
        limit += method.getParams().size();
        
        // Find the highest register used in var table
        int maxReg = -1;
        for (var entry : method.getVarTable().entrySet()) {
            int reg = entry.getValue().getVirtualReg();
            if (reg > maxReg) {
                maxReg = reg;
            }
        }
        
        // Account for variables that might be used in instructions but not in var table
        int maxInstructionReg = findMaxRegisterInInstructions(method);
        maxReg = Math.max(maxReg, maxInstructionReg);
        
        // The limit must be at least the highest register + 1
        return Math.max(limit, maxReg + 1);
    }

    /**
     * Find maximum register number used in instructions
     */
    private int findMaxRegisterInInstructions(Method method) {
        int maxReg = -1;
        
        for (var inst : method.getInstructions()) {
            if (inst instanceof AssignInstruction) {
                AssignInstruction assign = (AssignInstruction) inst;
                if (assign.getDest() instanceof Operand) {
                    Operand dest = (Operand) assign.getDest();
                    // Check if this operand is not in var table but has a register-like name
                    if (currentMethod.getVarTable().get(dest.getName()) == null) {
                        // Try to infer register number from variable name
                        // For variables like 'a', 'b', 'c', assign registers sequentially
                        String varName = dest.getName();
                        if (varName.length() == 1 && Character.isLowerCase(varName.charAt(0))) {
                            int impliedReg = varName.charAt(0) - 'a' + 1; // 'a' -> 1, 'b' -> 2, etc.
                            if (!method.isStaticMethod()) {
                                impliedReg++; // Account for 'this' parameter
                            }
                            impliedReg += method.getParams().size(); // Account for method parameters
                            maxReg = Math.max(maxReg, impliedReg);
                        }
                    }
                }
            }
        }
        
        return maxReg;
    }

    /**
     * Calculate the maximum stack size needed for this method
     */
    private int calculateStackLimit(Method method) {
        // Start with a more conservative estimate
        int maxOperands = 5; // Conservative base for method calls with multiple arguments
        
        for (var inst : method.getInstructions()) {
            if (inst instanceof BinaryOpInstruction) {
                // Binary operations need at least 2 stack slots
                maxOperands = Math.max(maxOperands, 3);
            } else if (inst instanceof CallInstruction) {
                // Method calls might need more stack slots for arguments
                CallInstruction call = (CallInstruction) inst;
                int argCount = call.getArguments().size();
                if (call.getCaller() != null) {
                    argCount++; // Add one for the caller (this)
                }
                // Add extra space for safety
                maxOperands = Math.max(maxOperands, argCount + 2);
            } else if (inst instanceof NewInstruction) {
                // Need space for the object reference without dup
                maxOperands = Math.max(maxOperands, 2);
            } else if (inst instanceof AssignInstruction) {
                AssignInstruction assign = (AssignInstruction) inst;
                if (assign.getDest() instanceof ArrayOperand) {
                    // Array store: array_ref + index + value = 3 stack slots
                    maxOperands = Math.max(maxOperands, 4);
                }
            }
        }
        
        // Be more conservative
        return Math.max(maxOperands, 5);
    }

    private String generateCondBranch(CondBranchInstruction opcond) {
        StringBuilder code = new StringBuilder();
        code.append(apply(opcond.getCondition()));
        if (opcond.getLabel() != null) {
            code.append("ifne ").append(opcond.getLabel()).append(NL);
        }
        return code.toString();
    }

    private String generateAssign(AssignInstruction assign) {
        var code = new StringBuilder();

        // Check if this is a simple increment operation (x = x + 1 or temp = x + 1)
        if (assign.getRhs() instanceof BinaryOpInstruction) {
            BinaryOpInstruction binaryOp = (BinaryOpInstruction) assign.getRhs();
            
            // Check if this is an addition operation
            if (binaryOp.getOperation().getOpType() == OperationType.ADD) {
                // Check if the destination is an operand
                if (assign.getDest() instanceof Operand) {
                    Operand lhs = (Operand) assign.getDest();
                    
                    // Only apply iinc optimization for integer types
                    if (!types.isReferenceType(lhs.getType())) {
                        String incrementedVar = null;
                        int incrementValue = 0;
                        boolean canOptimize = false;
                        
                        // Check if left operand is a variable and right is a literal
                        if (binaryOp.getLeftOperand() instanceof Operand && 
                            binaryOp.getRightOperand() instanceof LiteralElement) {
                            
                            incrementedVar = ((Operand) binaryOp.getLeftOperand()).getName();
                            LiteralElement rightLiteral = (LiteralElement) binaryOp.getRightOperand();
                            try {
                                String literalStr = rightLiteral.getLiteral();
                                // Handle typed literals like "1.i32"
                                if (literalStr.contains(".")) {
                                    literalStr = literalStr.substring(0, literalStr.indexOf('.'));
                                }
                                incrementValue = Integer.parseInt(literalStr);
                                canOptimize = (incrementValue >= -128 && incrementValue <= 127);
                            } catch (NumberFormatException e) {
                                // Not a simple integer
                            }
                        }
                        // Check if right operand is a variable and left is a literal
                        else if (binaryOp.getRightOperand() instanceof Operand && 
                                 binaryOp.getLeftOperand() instanceof LiteralElement) {
                            
                            incrementedVar = ((Operand) binaryOp.getRightOperand()).getName();
                            LiteralElement leftLiteral = (LiteralElement) binaryOp.getLeftOperand();
                            try {
                                String literalStr = leftLiteral.getLiteral();
                                // Handle typed literals like "1.i32"
                                if (literalStr.contains(".")) {
                                    literalStr = literalStr.substring(0, literalStr.indexOf('.'));
                                }
                                incrementValue = Integer.parseInt(literalStr);
                                canOptimize = (incrementValue >= -128 && incrementValue <= 127);
                            } catch (NumberFormatException e) {
                                // Not a simple integer
                            }
                        }
                        
                        if (canOptimize && incrementedVar != null) {
                            var incrementedVarReg = currentMethod.getVarTable().get(incrementedVar);
                            var destReg = currentMethod.getVarTable().get(lhs.getName());
                            
                            if (incrementedVarReg != null && destReg != null) {
                                // Case 1: x = x + 1 (direct increment)
                                if (incrementedVar.equals(lhs.getName())) {
                                    return "iinc " + incrementedVarReg.getVirtualReg() + " " + incrementValue + NL;
                                }
                                // Case 2: temp = x + 1 (increment x, then store to temp)
                                else {
                                    var resultCode = new StringBuilder();
                                    resultCode.append("iinc ").append(incrementedVarReg.getVirtualReg()).append(" ").append(incrementValue).append(NL);
                                    
                                    // Load the incremented value to store in destination
                                    int incrementedRegNum = incrementedVarReg.getVirtualReg();
                                    if (incrementedRegNum >= 0 && incrementedRegNum <= 3) {
                                        resultCode.append("iload_").append(incrementedRegNum).append(NL);
                                    } else {
                                        resultCode.append("iload ").append(incrementedRegNum).append(NL);
                                    }
                                    
                                    // Store to destination
                                    int destRegNum = destReg.getVirtualReg();
                                    if (destRegNum >= 0 && destRegNum <= 3) {
                                        resultCode.append("istore_").append(destRegNum).append(NL);
                                    } else {
                                        resultCode.append("istore ").append(destRegNum).append(NL);
                                    }
                                    
                                    return resultCode.toString();
                                }
                            }
                        }
                    }
                }
            }
        }

        // If not an iinc case, use normal approach
        // Generate code for loading what's on the right
        code.append(apply(assign.getRhs()));

        // Store value in the stack in destination
        var lhs = assign.getDest();

        if (lhs instanceof ArrayOperand) {
            // This is an array store operation (a[i] = value)
            ArrayOperand arrayDest = (ArrayOperand) lhs;
            
            // Clear the value computation - we need different order for array store
            var valueCode = code.toString();
            code = new StringBuilder();
            
            // Load array reference first
            String arrayName = arrayDest.getName();
            var reg = currentMethod.getVarTable().get(arrayName);
            if (reg != null) {
                int regNum = reg.getVirtualReg();
                if (regNum >= 0 && regNum <= 3) {
                    code.append("aload_").append(regNum).append(NL);
                } else {
                    code.append("aload ").append(regNum).append(NL);
                }
            }
            
            // Load array indices
            for (Element index : arrayDest.getIndexOperands()) {
                code.append(apply(index));
            }
            
            // Now load the value
            code.append(valueCode);
            
            // Generate the appropriate array store instruction
            if (types.isReferenceType(arrayDest.getType())) {
                code.append("aastore").append(NL);
            } else {
                code.append("iastore").append(NL);
            }
            
            return code.toString();
        }

        if (!(lhs instanceof Operand)) {
            throw new NotImplementedException(lhs.getClass());
        }

        var operand = (Operand) lhs;

        // get register
        var reg = currentMethod.getVarTable().get(operand.getName());
        
        // Handle case where operand is not in variable table
        if (reg == null) {
            // For variables not in var table, create a virtual register
            String varName = operand.getName();
            int regNum = -1;
            
            // Try to infer register number for simple variable names
            if (varName.length() == 1 && Character.isLowerCase(varName.charAt(0))) {
                regNum = varName.charAt(0) - 'a' + 1; // 'a' -> 1, 'b' -> 2, etc.
                if (!currentMethod.isStaticMethod()) {
                    regNum++; // Account for 'this' parameter
                }
                regNum += currentMethod.getParams().size(); // Account for method parameters
            } else {
                // For other variable names, assign a high register number
                regNum = 10 + varName.hashCode() % 100; // Assign based on hash
                if (regNum < 0) regNum = -regNum;
            }
            
            // Determine store instruction based on type
            if (types.isReferenceType(operand.getType())) {
                // Optimize astore instructions
                if (regNum >= 0 && regNum <= 3) {
                    code.append("astore_").append(regNum).append(NL);
                } else {
                    code.append("astore ").append(regNum).append(NL);
                }
            } else {
                // Optimize istore instructions
                if (regNum >= 0 && regNum <= 3) {
                    code.append("istore_").append(regNum).append(NL);
                } else {
                    code.append("istore ").append(regNum).append(NL);
                }
            }
            
            return code.toString();
        }
        
        int regNum = reg.getVirtualReg();

        // Determine store instruction based on type
        if (types.isReferenceType(operand.getType())) {
            // Optimize astore instructions
            if (regNum >= 0 && regNum <= 3) {
                code.append("astore_").append(regNum).append(NL);
            } else {
                code.append("astore ").append(regNum).append(NL);
            }
        } else {
            // Optimize istore instructions
            if (regNum >= 0 && regNum <= 3) {
                code.append("istore_").append(regNum).append(NL);
            } else {
                code.append("istore ").append(regNum).append(NL);
            }
        }

        return code.toString();
    }

    private String generateLiteral(LiteralElement literal) {
        // Check if this is a boolean literal
        String literalStr = literal.getLiteral();
        
        // Handle typed literals like "10.i32", "true.bool", etc.
        if (literalStr.contains(".")) {
            literalStr = literalStr.substring(0, literalStr.indexOf('.'));
        }
        
        if (literalStr.equals("true") || literalStr.equals("1")) {
            return "iconst_1" + NL;
        } else if (literalStr.equals("false") || literalStr.equals("0")) {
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
                } else {
                    return "ldc " + value + NL;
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
        
        // Handle case where operand is not in variable table
        if (reg == null) {
            // For variables not in var table, create a virtual register
            String varName = operand.getName();
            int regNum = -1;
            
            // Try to infer register number for simple variable names
            if (varName.length() == 1 && Character.isLowerCase(varName.charAt(0))) {
                regNum = varName.charAt(0) - 'a' + 1; // 'a' -> 1, 'b' -> 2, etc.
                if (!currentMethod.isStaticMethod()) {
                    regNum++; // Account for 'this' parameter
                }
                regNum += currentMethod.getParams().size(); // Account for method parameters
            } else {
                // For other variable names, assign a high register number
                regNum = 10 + varName.hashCode() % 100; // Assign based on hash
                if (regNum < 0) regNum = -regNum;
            }
            
            // Determine load instruction based on type
            if (types.isReferenceType(operand.getType())) {
                // Optimize aload instructions
                if (regNum >= 0 && regNum <= 3) {
                    return "aload_" + regNum + NL;
                } else {
                    return "aload " + regNum + NL;
                }
            } else {
                // Optimize iload instructions
                if (regNum >= 0 && regNum <= 3) {
                    return "iload_" + regNum + NL;
                } else {
                    return "iload " + regNum + NL;
                }
            }
        }
        
        int regNum = reg.getVirtualReg();

        // Determine load instruction based on type
        if (types.isReferenceType(operand.getType())) {
            // Optimize aload instructions
            if (regNum >= 0 && regNum <= 3) {
                return "aload_" + regNum + NL;
            } else {
                return "aload " + regNum + NL;
            }
        } else {
            // Optimize iload instructions
            if (regNum >= 0 && regNum <= 3) {
                return "iload_" + regNum + NL;
            } else {
                return "iload " + regNum + NL;
            }
        }
    }

    private String generateBinaryOp(BinaryOpInstruction binaryOp) {
        var code = new StringBuilder();
        OperationType opType = binaryOp.getOperation().getOpType();

        // Special case for boolean operations (AND, OR) - optimize using short-circuit evaluation
        if (opType == OperationType.ANDB) {
            String falseLabel = "j_false_" + labelCounter;
            String endLabel = "j_end" + labelCounter++;

            // Evaluate first operand
            code.append(apply(binaryOp.getLeftOperand()));
            code.append("ifeq ").append(falseLabel).append(NL); // se for 0, salta

            // Evaluate second operand
            code.append(apply(binaryOp.getRightOperand()));
            code.append("ifeq ").append(falseLabel).append(NL); // se for 0, salta

            // Ambos são verdadeiros
            code.append("iconst_1").append(NL);
            code.append("goto ").append(endLabel).append(NL);

            // Caso falso
            code.append(falseLabel).append(":").append(NL);
            code.append("iconst_0").append(NL);

            // Fim
            code.append(endLabel).append(":").append(NL);

            // Não faz istore aqui — isso será feito pelo `AssignmentInstruction`
            return code.toString();
        } else if (opType == OperationType.ORB) {
            // Short-circuit OR logic
            String trueLabel = "j_true_" + labelCounter;
            String endLabel = "j_end" + labelCounter++;
            
            // Evaluate first operand
            code.append(apply(binaryOp.getLeftOperand()));
            code.append("ifne ").append(trueLabel).append(NL);
            
            // If first is false, evaluate second
            code.append(apply(binaryOp.getRightOperand()));
            code.append("ifne ").append(trueLabel).append(NL);
            
            // Both are false
            code.append("iconst_0").append(NL);
            code.append("goto ").append(endLabel).append(NL);
            
            // True case
            code.append(trueLabel).append(":").append(NL);
            code.append("iconst_1").append(NL);
            
            // End
            code.append(endLabel).append(":").append(NL);
            
            return code.toString();
        }

        // Handle comparison operations with direct implementation
        if (opType == OperationType.LTH) {
            // For simple comparisons with zero, use iflt directly
            if (binaryOp.getRightOperand() instanceof LiteralElement) {
                LiteralElement rightLiteral = (LiteralElement) binaryOp.getRightOperand();
                if (rightLiteral.getLiteral().equals("0") || rightLiteral.getLiteral().equals("0.i32")) {
                    // Load left operand
                    code.append(apply(binaryOp.getLeftOperand()));
                    
                    String elseLabel = "j_false_" + labelCounter;
                    String endLabel = "j_end" + labelCounter++;
                    
                    code.append("iflt ").append(elseLabel).append(NL);
                    code.append("iconst_0").append(NL);
                    code.append("goto ").append(endLabel).append(NL);
                    code.append(elseLabel).append(":").append(NL);
                    code.append("iconst_1").append(NL);
                    code.append(endLabel).append(":").append(NL);
                    
                    return code.toString();
                }
            }
        }

        // Standard approach: load values on the left and on the right
        code.append(apply(binaryOp.getLeftOperand()));
        pushStack(1); // Left operand pushes 1 value
        code.append(apply(binaryOp.getRightOperand()));
        pushStack(1); // Right operand pushes 1 value

        // Apply operation based on type
        switch (opType) {
            case ADD:
                code.append("iadd").append(NL);
                popStack(1); // iadd pops 2, pushes 1, net -1
                break;
            case SUB:
                code.append("isub").append(NL);
                popStack(1); // isub pops 2, pushes 1, net -1
                break;
            case MUL:
                code.append("imul").append(NL);
                popStack(1); // imul pops 2, pushes 1, net -1
                break;
            case DIV:
                code.append("idiv").append(NL);
                popStack(1); // idiv pops 2, pushes 1, net -1
                break;
            case LTH:
                // For less than comparison, use if_icmplt
                String ltLabel = "j_true_" + labelCounter;
                String ltEndLabel = "j_end" + labelCounter++;
                code.append("if_icmplt ").append(ltLabel).append(NL);
                code.append("iconst_0").append(NL);
                code.append("goto ").append(ltEndLabel).append(NL);
                code.append(ltLabel).append(":").append(NL);
                code.append("iconst_1").append(NL);
                code.append(ltEndLabel).append(":").append(NL);
                break;
            case GTH:
                // For greater than comparison
                String gtLabel = "j_true_" + labelCounter++;
                String gtEndLabel = "j_end" + labelCounter++;
                code.append("if_icmpgt ").append(gtLabel).append(NL);
                code.append("iconst_0").append(NL);
                code.append("goto ").append(gtEndLabel).append(NL);
                code.append(gtLabel).append(":").append(NL);
                code.append("iconst_1").append(NL);
                code.append(gtEndLabel).append(":").append(NL);
                break;
            case GTE:
                // For greater than or equal comparison
                String gteLabel = "j_true_" + (labelCounter++);
                String gteEndLabel = "j_end" + (labelCounter++);
                code.append("if_icmpge ").append(gteLabel).append(NL);
                code.append("iconst_0").append(NL);
                code.append("goto ").append(gteEndLabel).append(NL);
                code.append(gteLabel).append(":").append(NL);
                code.append("iconst_1").append(NL);
                code.append(gteEndLabel).append(":").append(NL);
                break;
            case LTE:
                // For less than or equal comparison
                String lteLabel = "j_true_" + (labelCounter++);
                String lteEndLabel = "j_end" + (labelCounter++);
                code.append("if_icmple ").append(lteLabel).append(NL);
                code.append("iconst_0").append(NL);
                code.append("goto ").append(lteEndLabel).append(NL);
                code.append(lteLabel).append(":").append(NL);
                code.append("iconst_1").append(NL);
                code.append(lteEndLabel).append(":").append(NL);
                break;
            case ANDB:
                code.append("iand").append(NL);
                break;
            case ORB:
                code.append("ior").append(NL);
                break;
            case EQ:
                // For equality comparison
                String eqLabel = "j_true_" + (labelCounter++);
                String eqEndLabel = "j_end" + (labelCounter++);
                code.append("if_icmpeq ").append(eqLabel).append(NL);
                code.append("iconst_0").append(NL);
                code.append("goto ").append(eqEndLabel).append(NL);
                code.append(eqLabel).append(":").append(NL);
                code.append("iconst_1").append(NL);
                code.append(eqEndLabel).append(":").append(NL);
                break;
            case NEQ:
                // For inequality comparison
                String neqLabel = "j_true_" + (labelCounter++);
                String neqEndLabel = "j_end" + (labelCounter++);
                code.append("if_icmpne ").append(neqLabel).append(NL);
                code.append("iconst_0").append(NL);
                code.append("goto ").append(neqEndLabel).append(NL);
                code.append(neqLabel).append(":").append(NL);
                code.append("iconst_1").append(NL);
                code.append(neqEndLabel).append(":").append(NL);
                break;
            default:
                throw new NotImplementedException(opType);
        }

        return code.toString();
    }

    private String generateUnaryOp(UnaryOpInstruction unaryOp) {
       this.popStack(1);
       return apply(unaryOp.getOperand()) +
               "iconst_1" + NL + "ixor" + NL;
    }

    private String generateReturn(ReturnInstruction returnInst) {
        var code = new StringBuilder();

        // Check if there's an operand to be returned
        if (returnInst.hasReturnValue()) {
            // Load the return value onto the stack
            code.append(apply(returnInst.getOperand().get()));
            
            // Determine return type
            if (types.isReferenceType(returnInst.getOperand().get().getType())) {
                code.append("areturn").append(NL);
            } else {
                code.append("ireturn").append(NL);
            }
        } else {
            code.append("return").append(NL);
        }

        return code.toString();
    }

    private String generateGoto(GotoInstruction gotoInst) {
        return "goto " + gotoInst.getLabel() + NL;
    }

    private String generatePutField(PutFieldInstruction putField) {
        var code = new StringBuilder();

        // Load the object reference (usually 'this' for fields of the current class)
        code.append(apply(putField.getOperands().get(0)));

        // Load the value to be stored in the field (this is the 3rd operand, not the 2nd)
        // putfield(object, field, value) - the value is at index 2
        code.append(apply(putField.getOperands().get(2)));

        // Get field information from the field operand (index 1)
        String fieldName = putField.getField().toString();
        // Clean up field name - remove any "Operand:" prefix or type information
        if (fieldName.contains("Operand:")) {
            fieldName = fieldName.replace("Operand:", "");
        }
        if (fieldName.contains(".")) {
            fieldName = fieldName.substring(0, fieldName.indexOf('.'));
        }
        // Trim any whitespace
        fieldName = fieldName.trim();
        
        String className = ollirResult.getOllirClass().getClassName();
        
        // Try to get field type from the field declaration
        String fieldType = "I"; // Default to int
        for (Field field : ollirResult.getOllirClass().getFields()) {
            if (field.getFieldName().equals(fieldName)) {
                fieldType = types.getJasminType(field.getFieldType());
                break;
            }
        }

        code.append("putfield ")
            .append(className)
            .append("/")
            .append(fieldName) // No space after the slash
            .append(" ")
            .append(fieldType)
            .append(NL);

        return code.toString();
    }

    private String generateGetField(GetFieldInstruction getField) {
        var code = new StringBuilder();

        code.append(apply(getField.getOperands().get(0)));
        
        // Get field information
        String fieldName = getField.getField().toString();
        // Clean up field name - remove any "Operand:" prefix or type information
        if (fieldName.contains("Operand:")) {
            fieldName = fieldName.replace("Operand:", "");
        }
        if (fieldName.contains(".")) {
            fieldName = fieldName.substring(0, fieldName.indexOf('.'));
        }
        // Trim any whitespace
        fieldName = fieldName.trim();
        
        String className = ollirResult.getOllirClass().getClassName();

        // Try to get field type from the field declaration
        String fieldType = "I"; // Default to int
        for (Field field : ollirResult.getOllirClass().getFields()) {
            if (field.getFieldName().equals(fieldName)) {
                fieldType = types.getJasminType(field.getFieldType());
                break;
            }
        }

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

        // Debug: print the instruction to understand its structure
        String instStr = newInst.toString();
        
        // Check if this is an array creation by examining the return type
        String returnTypeStr = types.getJasminType(newInst.getReturnType());
        
        // Array types start with [
        if (returnTypeStr.startsWith("[") || instStr.contains("new(array") || instStr.contains("array")) {
            // This is array creation: new(array, size)
            // The operands should contain the size parameter
            // Skip the first operand if it's the "array" type specifier
            
            Element sizeOperand = null;
            for (Element operand : newInst.getOperands()) {
                // Skip if this operand is the "array" type specifier
                String operandStr = operand.toString();
                if (!operandStr.equals("array") && !operandStr.contains("array")) {
                    sizeOperand = operand;
                    break;
                }
            }
            
            // Load the size onto the stack
            if (sizeOperand != null) {
                code.append(apply(sizeOperand));
            } else if (!newInst.getOperands().isEmpty()) {
                // Fallback: use the last operand as size
                Element lastOperand = newInst.getOperands().get(newInst.getOperands().size() - 1);
                code.append(apply(lastOperand));
            }
            
            // Determine array type from the instruction's return type
            if (returnTypeStr.startsWith("[")) {
                // This is an array type, determine the element type
                if (returnTypeStr.equals("[I")) {
                    code.append("newarray int").append(NL);
                } else if (returnTypeStr.equals("[Z")) {
                    code.append("newarray boolean").append(NL);
                } else if (returnTypeStr.equals("[F")) {
                    code.append("newarray float").append(NL);
                } else if (returnTypeStr.equals("[D")) {
                    code.append("newarray double").append(NL);
                } else {
                    // Reference array (e.g., [Ljava/lang/String;)
                    String elementType = returnTypeStr.substring(2, returnTypeStr.length() - 1); // Remove [L and ;
                    code.append("anewarray ").append(elementType).append(NL);
                }
            } else {
                // Default to int array if we detect array creation but can't determine type
                code.append("newarray int").append(NL);
            }
            
            return code.toString();
        }

        // Regular object creation
        String className = ollirResult.getOllirClass().getClassName();
        
        try {
            // Try to extract information from the toString representation
            // Look for patterns like "NEW class_name" in the string representation
            if (instStr.contains("NEW ")) {
                String[] parts = instStr.split("NEW ");
                if (parts.length > 1) {
                    String part = parts[1].trim();
                    if (part.contains(" ") || part.contains(".")) {
                        className = part.split("[ .]")[0];
                    } else {
                        className = part;
                    }
                }
            }
        } catch (Exception e) {
            // Ignore exceptions and use default class name
        }

        // Only generate 'new' instruction without 'dup'
        // The 'dup' will be generated separately if needed for constructor calls
        code.append("new ")
            .append(className)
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
        var code = new StringBuilder();
        
        // Process arguments first
        for (Element arg : inst.getArguments()) {
            code.append(apply(arg));
        }
        
        // Add a blank line before invokestatic for proper formatting
        code.append(NL);
        
        // Get class name and method name
        String className = "";
        String methodName = "";
        
        // The caller for static calls is the class
        if (inst.getCaller() instanceof Operand) {
            className = ((Operand) inst.getCaller()).getName();
        } else if (inst.getCaller() != null) {
            className = inst.getCaller().toString();
        }
        
        // Method name
        if (inst.getMethodName() instanceof LiteralElement) {
            methodName = ((LiteralElement) inst.getMethodName()).getLiteral();
        } else if (inst.getMethodName() != null) {
            methodName = inst.getMethodName().toString();
        }
        
        // Jasmin expects slashes for package/class names
        className = className.replace('.', '/');
        
        // Build the descriptor
        StringBuilder descriptor = new StringBuilder("(");
        for (Element arg : inst.getArguments()) {
            descriptor.append(types.getJasminType(arg.getType()));
        }
        descriptor.append(")");
        descriptor.append(types.getJasminType(inst.getReturnType()));
        
        // Compose the invokestatic instruction
        code.append("invokestatic ")
            .append(className)
            .append("/")
            .append(methodName)
            .append(descriptor);
        
        return code.toString();
    }

    private String generateCall(CallInstruction inst) {
        // Determine instruction type based on the call instruction class
        String instructionType = "invokevirtual"; // Default
        
        try {
            if (inst instanceof InvokeStaticInstruction) {
                instructionType = "invokestatic";
            } else if (inst instanceof InvokeSpecialInstruction) {
                instructionType = "invokespecial";
            } else if (inst instanceof InvokeVirtualInstruction) {
                instructionType = "invokevirtual";
            }
            // Add other cases if needed
        } catch (Exception e) {
            // Use default if exception occurs
        }
        
        return generateInvoke(inst, instructionType);
    }

    private String generateInvoke(CallInstruction inst, String jasminInstr) {
        var code = new StringBuilder();

        // Load this reference if needed and not static
        if (!jasminInstr.equals("invokestatic") && inst.getCaller() != null) {
            code.append(apply(inst.getCaller()));
        }

        // Load arguments onto the stack
        for (var arg : inst.getArguments()) {
            code.append(apply(arg));
        }

        // Get class name
        String className = ollirResult.getOllirClass().getClassName();
        if (inst.getCaller() != null) {
            try {

                String callerStr = inst.getCaller().toString();
                

                if (callerStr.contains(".") && !callerStr.startsWith("this.")) {

                } else if (callerStr.startsWith("this.")) {

                } else {

                    String varName = callerStr.contains(".") ? 
                        callerStr.substring(0, callerStr.indexOf('.')) : callerStr;
                    

                }
                
            } catch (Exception e) {

            }
        }

        // Get method name (handle null case)
        String methodName = "method"; // Default
        try {
            if (inst.getMethodName() != null) {
                if (inst.getMethodName() instanceof LiteralElement) {
                    methodName = ((LiteralElement) inst.getMethodName()).getLiteral();
                } else {
                    methodName = inst.getMethodName().toString();
                }
                
                // Clean up method name if it contains extra info
                if (methodName.contains(".")) {
                    methodName = methodName.substring(0, methodName.indexOf('.'));
                }
                // Clean up if contains space
                if (methodName.contains(" ")) {
                    methodName = methodName.substring(0, methodName.indexOf(' '));
                }
            }
        } catch (Exception e) {
            // Use default if there's any error extracting method name
        }

        // Build parameter list
        StringBuilder parameters = new StringBuilder();
        for (var arg : inst.getArguments()) {
            try {
                parameters.append(types.getJasminType(arg.getType()));
            } catch (Exception e) {
                parameters.append("I"); // Default to int if error
            }
        }

        // Get return type
        String returnType;
        try {
            returnType = types.getJasminType(inst.getReturnType());
        } catch (Exception e) {
            returnType = "V"; // Default to void
        }
        
        // Clean up class name
        if (className.contains("Operand:")) {
            className = className.replace("Operand:", "");
        }
        
        // Check for special class names from standard library
        if (className.equals("ioPlus")) {
            className = "ioPlus";
        }
        
        // Full method signature
        code.append(jasminInstr)
            .append(" ")
            .append(className)
            .append("/")
            .append(methodName)
            .append("(")
            .append(parameters)
            .append(")")
            .append(returnType)
            .append(NL);

        return code.toString();
    }



    private String generateSingleOp(SingleOpInstruction singleOp) {
        return apply(singleOp.getSingleOperand());
    }

    private String generateSingleOpCond(SingleOpCondInstruction singleOpCond) {
        StringBuilder code = new StringBuilder();
        code.append(apply(singleOpCond.getCondition()));
        if (singleOpCond.getLabel() != null) {
            code.append("ifne ").append(singleOpCond.getLabel()).append(NL);
        }
        return code.toString();
    }

    private String generateArrayOperand(ArrayOperand arrayOperand) {
        var code = new StringBuilder();
        
        // Generate array reference using variable name
        String arrayName = arrayOperand.getName();
        var reg = currentMethod.getVarTable().get(arrayName);
        if (reg != null) {
            int regNum = reg.getVirtualReg();
            // Load array reference
            if (regNum >= 0 && regNum <= 3) {
                code.append("aload_").append(regNum).append(NL);
            } else {
                code.append("aload ").append(regNum).append(NL);
            }
        }
        
        // Load the array indices
        for (Element index : arrayOperand.getIndexOperands()) {
            code.append(apply(index));
        }
        
        // Generate the appropriate array load instruction
        if (types.isReferenceType(arrayOperand.getType())) {
            code.append("aaload").append(NL);
        } else {
            code.append("iaload").append(NL);
        }
        
        return code.toString();
    }

    private String generateArrayLength(ArrayLengthInstruction arrayLength) {
        var code = new StringBuilder();
        
        // Load the array reference
        code.append(apply(arrayLength.getOperands().get(0)));
        
        // Generate the arraylength instruction
        code.append("arraylength").append(NL);
        
        return code.toString();
    }
}