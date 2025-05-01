package pt.up.fe.comp2025.optimization;

import org.specs.comp.ollir.Method;
import org.specs.comp.ollir.ClassUnit;
import org.specs.comp.ollir.Descriptor;
import org.specs.comp.ollir.VarScope;

import java.util.*;

public class RegisterAllocation {
    private final ClassUnit classUnit;
    private final int maxRegisters;

    public RegisterAllocation(ClassUnit classUnit, int maxRegisters) {
        this.classUnit = classUnit;
        // If maxRegisters is -1, don't perform any allocation
        this.maxRegisters = maxRegisters;
    }

    public void allocate() {
        // Skip if no register allocation is needed
        if (maxRegisters < 0) {
            return;
        }

        System.out.println("Starting register allocation with " + maxRegisters + " registers");
        
        // Perform register allocation for each method in the class
        for (Method method : classUnit.getMethods()) {
            // Skip allocation for constructors for now
            if (method.isConstructMethod()) {
                continue;
            }
            
            System.out.println("Allocating registers for method: " + method.getMethodName());
            
            // Create an interference graph for the method
            InterferenceGraph interferenceGraph = new InterferenceGraph(method);
            interferenceGraph.printGraph();
            
            // Allocate registers using graph coloring
            Map<String, Integer> colorAssignment = graphColoring(interferenceGraph);
            
            // Apply the register assignments to the method
            applyRegisterAssignment(method, colorAssignment);
            
            System.out.println("Register allocation for method " + method.getMethodName() + " completed");
        }
    }
    
    /**
     * Implements graph coloring algorithm for register allocation
     */
    private Map<String, Integer> graphColoring(InterferenceGraph graph) {
        Map<String, Integer> colorAssignment = new HashMap<>();
        
        // Stack for storing nodes in elimination order
        Stack<String> stack = new Stack<>();
        
        // Copy of the graph for simulation
        Set<String> remainingNodes = new HashSet<>(graph.getVariables());
        Map<String, Set<String>> adjacencyMap = new HashMap<>();
        
        // Initialize the simulation copy
        for (String var : graph.getVariables()) {
            adjacencyMap.put(var, new HashSet<>(graph.getInterferences(var)));
        }
        
        // Simplify: repeatedly remove nodes with degree < maxRegisters
        while (!remainingNodes.isEmpty()) {
            boolean simplified = false;
            
            // Try to find a low-degree node to remove
            for (String var : new HashSet<>(remainingNodes)) {
                if (adjacencyMap.get(var).size() < maxRegisters) {
                    // Remove this node from the graph
                    stack.push(var);
                    remainingNodes.remove(var);
                    
                    // Update adjacency lists
                    for (String neighbor : adjacencyMap.get(var)) {
                        adjacencyMap.get(neighbor).remove(var);
                    }
                    
                    simplified = true;
                    break;
                }
            }
            
            // If no node can be simplified, spill a node
            if (!simplified && !remainingNodes.isEmpty()) {
                // Choose highest-degree node for potential spilling
                String spillCandidate = null;
                int maxDegree = -1;
                
                for (String var : remainingNodes) {
                    if (adjacencyMap.get(var).size() > maxDegree) {
                        maxDegree = adjacencyMap.get(var).size();
                        spillCandidate = var;
                    }
                }
                
                // Remove the spill candidate
                stack.push(spillCandidate);
                remainingNodes.remove(spillCandidate);
                
                // Update adjacency lists
                for (String neighbor : adjacencyMap.get(spillCandidate)) {
                    adjacencyMap.get(neighbor).remove(spillCandidate);
                }
                
                System.out.println("Potential spill candidate: " + spillCandidate);
            }
        }
        
        // Select: Assign colors to nodes
        while (!stack.isEmpty()) {
            String var = stack.pop();
            
            // Find the first available color (register)
            Set<Integer> usedColors = new HashSet<>();
            for (String neighbor : graph.getInterferences(var)) {
                if (colorAssignment.containsKey(neighbor)) {
                    usedColors.add(colorAssignment.get(neighbor));
                }
            }
            
            // Find the smallest available color
            int color = 0;
            while (usedColors.contains(color) && color < maxRegisters) {
                color++;
            }
            
            // If we found a color within the limit, assign it
            if (color < maxRegisters) {
                colorAssignment.put(var, color);
            } else {
                System.out.println("Spilling variable: " + var + " (no available register)");
                // In actual implementation, spilling would need to be handled
                // For now, we'll just use the first register
                colorAssignment.put(var, 0);
            }
        }
        
        // Print the coloring assignment for debugging
        System.out.println("Register assignments:");
        for (Map.Entry<String, Integer> entry : colorAssignment.entrySet()) {
            System.out.println(entry.getKey() + " -> Register " + entry.getValue());
        }
        
        return colorAssignment;
    }
    
    /**
     * Apply the computed register assignments to the OLLIR method
     */
    private void applyRegisterAssignment(Method method, Map<String, Integer> colorAssignment) {
        Map<String, Descriptor> varTable = method.getVarTable();
        
        // Update virtual registers in the variable table
        for (Map.Entry<String, Integer> entry : colorAssignment.entrySet()) {
            String varName = entry.getKey();
            int regNum = entry.getValue();
            
            if (varTable.containsKey(varName)) {
                Descriptor descriptor = varTable.get(varName);
                
                // Skip parameters (register 0 and 1 are reserved in JVM)
                if (descriptor.getScope() != VarScope.PARAMETER) {
                    // +2 for params (this and possibly args)
                    descriptor.setVirtualReg(regNum + 2);
                    System.out.println("Set " + varName + " to reg " + (regNum + 2));
                }
            }
        }
    }
}
