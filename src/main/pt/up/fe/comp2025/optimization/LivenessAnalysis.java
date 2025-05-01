package pt.up.fe.comp2025.optimization;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.Method;
import org.specs.comp.ollir.Element;
import org.specs.comp.ollir.inst.*;

import java.util.*;


public class LivenessAnalysis {

    private final Map<Instruction, Set<String>> in = new HashMap<>();
    private final Map<Instruction, Set<String>> out = new HashMap<>();
    private final Map<Instruction, Set<String>> def = new HashMap<>();
    private final Map<Instruction, Set<String>> use = new HashMap<>();

    private final List<Instruction> instructions;
    private final Method method;
    // Map from label to instruction
    private final Map<String, Instruction> labelMap;

    public LivenessAnalysis(Method method) {
        this.method = method;
        this.instructions = method.getInstructions();
        this.labelMap = buildLabelMap(method);
        buildDefUse();
        computeInOut();
        printLivenessInfo();
    }
    
    /**
     * Builds a map from label names to their corresponding instructions
     */
    private Map<String, Instruction> buildLabelMap(Method method) {
        Map<String, Instruction> result = new HashMap<>();
        
        // Method's labels are stored in a node map
        for (Map.Entry<String, Instruction> entry : method.getLabels().entrySet()) {
            result.put(entry.getKey(), entry.getValue());
        }
        
        return result;
    }

    private void buildDefUse() {
        for (Instruction inst : instructions) {
            Set<String> defSet = new HashSet<>();
            Set<String> useSet = new HashSet<>();

            // Process according to instruction type
            if (inst instanceof AssignInstruction) {
                AssignInstruction assign = (AssignInstruction) inst;
                
                // Get the defined variable (LHS)
                Element dest = assign.getDest();
                if (dest instanceof Operand) {
                    String varName = ((Operand) dest).getName();
                    // Only add non-temporary variables to def set
                    if (!varName.startsWith("temp") && !varName.startsWith("$")) {
                        defSet.add(varName);
                    }
                } else if (dest instanceof ArrayOperand) {
                    ArrayOperand arrayDest = (ArrayOperand) dest;
                    String arrayName = arrayDest.getName();
                    useSet.add(arrayName); // Array name is used
                    
                    // Array index is also used
                    for (Element indexElem : arrayDest.getIndexOperands()) {
                        addElementToUseSet(indexElem, useSet);
                    }
                }
                
                // Get used variables (RHS)
                if (assign.getRhs() instanceof BinaryOpInstruction) {
                    BinaryOpInstruction binOp = (BinaryOpInstruction) assign.getRhs();
                    addElementToUseSet(binOp.getLeftOperand(), useSet);
                    addElementToUseSet(binOp.getRightOperand(), useSet);
                } else if (assign.getRhs() instanceof UnaryOpInstruction) {
                    UnaryOpInstruction unaryOp = (UnaryOpInstruction) assign.getRhs();
                    addElementToUseSet(unaryOp.getOperand(), useSet);
                } else if (assign.getRhs() instanceof SingleOpInstruction) {
                    SingleOpInstruction singleOp = (SingleOpInstruction) assign.getRhs();
                    addElementToUseSet(singleOp.getSingleOperand(), useSet);
                } else if (assign.getRhs() instanceof CallInstruction) {
                    CallInstruction call = (CallInstruction) assign.getRhs();
                    // Add the invoked object if it's a virtual call
                    if (call instanceof InvokeVirtualInstruction || 
                        call instanceof InvokeSpecialInstruction) {
                        // Get the first argument (the object)
                        if (!call.getArguments().isEmpty()) {
                            addElementToUseSet(call.getArguments().get(0), useSet);
                        }
                    }
                    
                    // Add all call arguments
                    for (Element arg : call.getArguments()) {
                        addElementToUseSet(arg, useSet);
                    }
                }
            } else if (inst instanceof CallInstruction) {
                CallInstruction call = (CallInstruction) inst;
                // Add the invoked object if it's a virtual call
                if (call instanceof InvokeVirtualInstruction || 
                    call instanceof InvokeSpecialInstruction) {
                    // Get the first argument (the object)
                    if (!call.getArguments().isEmpty()) {
                        addElementToUseSet(call.getArguments().get(0), useSet);
                    }
                }
                
                // Add all call arguments
                for (Element arg : call.getArguments()) {
                    addElementToUseSet(arg, useSet);
                }
            } else if (inst instanceof ReturnInstruction) {
                ReturnInstruction ret = (ReturnInstruction) inst;
                if (ret.hasReturnValue()) {
                    // Get the operand safely from optional
                    ret.getOperand().ifPresent(op -> addElementToUseSet(op, useSet));
                }
            } else if (inst instanceof CondBranchInstruction) {
                CondBranchInstruction condBranch = (CondBranchInstruction) inst;
                // Add condition elements to use set
                for (Element elem : condBranch.getOperands()) {
                    addElementToUseSet(elem, useSet);
                }
            } else if (inst instanceof OpInstruction) {
                OpInstruction op = (OpInstruction) inst;
                for (Element elem : op.getOperands()) {
                    addElementToUseSet(elem, useSet);
                }
            }

            def.put(inst, defSet);
            use.put(inst, useSet);
            in.put(inst, new HashSet<>());
            out.put(inst, new HashSet<>());
        }
    }
    
    private void addElementToUseSet(Element element, Set<String> useSet) {
        if (element instanceof Operand) {
            Operand op = (Operand) element;
            // Only add variables, not literals or other elements
            if (!(element instanceof LiteralElement) && 
                !(op.getName().equals("this"))) {
                String varName = op.getName();
                // Only track non-temporary variables
                if (!varName.startsWith("temp") && !varName.startsWith("$")) {
                    useSet.add(varName);
                }
            }
        } else if (element instanceof ArrayOperand) {
            ArrayOperand arrayOp = (ArrayOperand) element;
            useSet.add(arrayOp.getName()); // Array name is used
            
            // Array index is also used
            for (Element indexElem : arrayOp.getIndexOperands()) {
                addElementToUseSet(indexElem, useSet);
            }
        }
    }

    private void computeInOut() {
        boolean changed;

        do {
            changed = false;

            for (int i = instructions.size() - 1; i >= 0; i--) {
                Instruction inst = instructions.get(i);
                Set<String> inOld = new HashSet<>(in.get(inst));
                Set<String> outOld = new HashSet<>(out.get(inst));

                // OUT[n] = U (IN[s]) for each successor s of n
                Set<String> newOut = new HashSet<>();
                for (Instruction succ : getSuccessors(inst)) {
                    newOut.addAll(in.get(succ));
                }

                // IN[n] = USE[n] ∪ (OUT[n] - DEF[n])
                Set<String> newIn = new HashSet<>(use.get(inst));
                Set<String> outMinusDef = new HashSet<>(newOut);
                outMinusDef.removeAll(def.get(inst));
                newIn.addAll(outMinusDef);

                out.put(inst, newOut);
                in.put(inst, newIn);

                if (!inOld.equals(newIn) || !outOld.equals(newOut)) {
                    changed = true;
                }
            }

        } while (changed);
    }

    private List<Instruction> getSuccessors(Instruction inst) {
        List<Instruction> successors = new ArrayList<>();
        int instIndex = instructions.indexOf(inst);
        
        // For most instructions, the successor is the next instruction in sequence
        if (instIndex < instructions.size() - 1 && 
            !(inst instanceof GotoInstruction) &&
            !(inst instanceof ReturnInstruction)) {
            
            successors.add(instructions.get(instIndex + 1));
        }
        
        // Add branch targets for conditional branches and gotos
        if (inst instanceof CondBranchInstruction) {
            CondBranchInstruction branch = (CondBranchInstruction) inst;
            String targetLabel = branch.getLabel();
            
            // Find the target instruction using the label map
            Instruction targetInst = labelMap.get(targetLabel);
            if (targetInst != null) {
                successors.add(targetInst);
            }
        } else if (inst instanceof GotoInstruction) {
            GotoInstruction gotoInst = (GotoInstruction) inst;
            String targetLabel = gotoInst.getLabel();
            
            // Find the target instruction using the label map
            Instruction targetInst = labelMap.get(targetLabel);
            if (targetInst != null) {
                successors.add(targetInst);
            }
        }
        
        return successors;
    }

    private void printLivenessInfo() {
        System.out.println("====== LIVENESS ANALYSIS FOR METHOD: " + method.getMethodName() + " ======");
        for (int i = 0; i < instructions.size(); i++) {
            Instruction inst = instructions.get(i);
            System.out.println("Instruction " + i + ": " + inst);
            System.out.println("  DEF: " + def.get(inst));
            System.out.println("  USE: " + use.get(inst));
            System.out.println("  IN : " + in.get(inst));
            System.out.println("  OUT: " + out.get(inst));
            System.out.println();
        }
        System.out.println("====== END LIVENESS ANALYSIS ======");
    }

    public Map<Instruction, Set<String>> getIn() {
        return in;
    }

    public Map<Instruction, Set<String>> getOut() {
        return out;
    }

    public Map<Instruction, Set<String>> getDef() {
        return def;
    }

    public Map<Instruction, Set<String>> getUse() {
        return use;
    }
    
    public List<Instruction> getInstructions() {
        return instructions;
    }
}
