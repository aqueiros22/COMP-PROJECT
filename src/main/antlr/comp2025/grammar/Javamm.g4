grammar Javamm;

@header {
    package pt.up.fe.comp2025;
}

CLASS : 'class' ;
INT : 'int' ;
PUBLIC : 'public' ;
RETURN : 'return' ;

INTEGER : '0' | [1-9][0-9]* ;

ID : [a-zA-Z_$][a-zA-Z_0-9]* ;

WS : [ \t\n\r\f]+ -> skip ;

COMMENT_SINGLE
    : '//' ~[\r\n]* -> skip
    ;

COMMENT_MULTI
    : '/*' .*? '*/' -> skip
    ;

program
    : (importDecl*) classDecl EOF
    ;

importDecl
    : 'import' name=ID ( '.' name=ID )* ';'
    ;

classDecl
    : CLASS name=ID ('extends' superClass=ID)? '{' (varDecl)* (methodDecl)* '}'
    ;

varDecl
    : type name=ID ';'
    ;

methodDecl locals[boolean isPublic=false, boolean isStatic=false]
    : (name=PUBLIC {$isPublic=true;})? ('static' {$isStatic=true;})?
        ( returnType=type name=ID '(' (param (',' param)*)? ')'
          '{' varDecl* stmt* returnStmt '}'
        | returnType=type name='main' '(' ID '[' ']' ID ')'
          '{' varDecl* stmt* '}'
        )
    ;
returnStmt
    : 'return' expr ';'
    ;
param
    : type name=ID
    ;

type locals[boolean isArray=false, boolean isVarargs=false]
    : name=INT { $isArray=false; $isVarargs=false; }
    | name=INT '[' ']' { $isArray=true; $isVarargs=false; }
    | name=INT '...' { $isArray=true; $isVarargs=true; }
    | name='boolean' { $isArray=false; $isVarargs=false; }
    | name=ID { $isArray=false; $isVarargs=false; }
    | name='void' { $isArray=false; $isVarargs=false; }
    ;

stmt
    : expr '=' expr ';' #assignStmt
    | 'return' expr ';' #returnStm
    | 'if' '(' expr ')' (stmt | '{' stmt* '}') ('else' (stmt | '{' stmt* '}'))? #if
    | 'while' '(' expr ')' stmt #while
    | '{' ( stmt )* '}' #block
    | expr ';' #exprStmt
    | name=ID '=' expr ';' #varDecls
    | name=ID '[' expr ']' '=' expr ';' #arrayAssign
    ;

expr
    : expr '|' expr                                      #or
    | expr ('*' | '/') expr                              #binaryExpr
    | expr ('+' | '-') expr                              #binaryExpr
    | expr ('<' | '<=' | '>' | '>=') expr                #binaryExpr
    | expr '&&' expr                                     #binaryExpr
    | expr '[' expr ']'                                  #arrayAccess
    | expr '.' 'length'                                  #length
    | expr '.' name=ID '(' (expr (',' expr)*)? ')'       #methodCall
    | 'new' 'int' '[' expr ']'                           #newIntArray
    | 'new' name=ID '(' ')'                              #newObject
    | '!' expr                                           #not
    | '(' expr ')'                                       #paren
    | '[' (expr (',' expr)*)? ']'                        #array
    | value=INTEGER                                      #integer
    | 'true'                                             #true
    | 'false'                                            #false
    | name=ID                                            #var
    | 'this'                                             #this
    ;
