package pt.up.fe.comp2025.backend;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.type.*;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.specs.util.SpecsCheck;
import pt.up.fe.specs.util.exceptions.NotImplementedException;

import java.util.HashMap;
import java.util.Map;

public class JasminUtils {

    private final OllirResult ollirResult;

    public JasminUtils(OllirResult ollirResult) {
        // Can be useful to have if you expand this class with more methods
        this.ollirResult = ollirResult;
    }

    public String getModifier(AccessModifier accessModifier) {
        return accessModifier != AccessModifier.DEFAULT ?
                accessModifier.name().toLowerCase() + " " :
                "";
    }
    
    /**
     * Infer Jasmin type descriptor from an OLLIR type
     */
    public String getJasminType(Type type) {
        if (type == null) {
            return "I"; // Default to integer
        }
        
        String typeString = type.toString();
        
        // Handle arrays
        if (type instanceof ArrayType) {
            try {
                return "[" + getJasminType(((ArrayType) type).getElementType());
            } catch (Exception e) {
                return "[I"; // Default to int array
            }
        }
        
        // Handle class types by detecting class references in the type string
        if (typeString.contains("CLASS")) {
            try {
                // Extract class name from string representation
                String className = typeString;
                // Remove "CLASS " prefix if present
                if (className.startsWith("CLASS ")) {
                    className = className.substring(6);
                }
                // Remove any type parameters or suffixes
                if (className.contains("<") || className.contains(" ")) {
                    className = className.split("[ <]")[0];
                }
                return "L" + className.replace(".", "/") + ";";
            } catch (Exception e) {
                return "Ljava/lang/Object;";
            }
        }
        
        // Try to infer type from the string representation
        if (typeString.contains("INT32")) {
            return "I";
        } else if (typeString.contains("BOOLEAN")) {
            return "Z";
        } else if (typeString.contains("STRING")) {
            return "Ljava/lang/String;";
        } else if (typeString.contains("VOID")) {
            return "V";
        }
        
        // Default to int
        return "I";
    }
    
    /**
     * Get method descriptor (parameters and return type)
     */
    public String getMethodDescriptor(Method method) {
        StringBuilder descriptor = new StringBuilder("(");
        
        // Add parameter types
        for (Element param : method.getParams()) {
            try {
                descriptor.append(getJasminType(param.getType()));
            } catch (Exception e) {
                descriptor.append("I"); // Default to int
            }
        }
        
        descriptor.append(")");
        
        // Add return type
        try {
            descriptor.append(getJasminType(method.getReturnType()));
        } catch (Exception e) {
            descriptor.append("I"); // Default to int
        }
        
        return descriptor.toString();
    }
    
    /**
     * Check if a type is a reference type (class, array, string)
     */
    public boolean isReferenceType(Type type) {
        if (type == null) {
            return false;
        }
        
        String typeString = type.toString();
        return type instanceof ClassType || 
               type instanceof ArrayType || 
               typeString.contains("STRING") || 
               typeString.contains("THIS") ||
               typeString.contains("OBJECTREF");
    }
}
