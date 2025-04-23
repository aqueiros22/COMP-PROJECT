grammar Javamm;

@header {
    package pt.up.fe.comp2025;
}

// Keywords
CLASS: 'class';
ELSE: 'else';
EXTENDS: 'extends';
IF: 'if';
IMPORT: 'import';
INT: 'int';
NEW: 'new';
PUBLIC: 'public';
RETURN: 'return';
STATIC: 'static';
THIS: 'this';
VOID: 'void';
WHILE: 'while';
TRUE: 'true';
FALSE: 'false';
MAIN: 'main';



INTEGER : '0' | [1-9][0-9]* ;

ID: [a-zA-Z][a-zA-Z0-9_]*;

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
    : IMPORT name+=ID ( '.' name+=ID )* ';'
    ;

classDecl
    : CLASS name=ID (EXTENDS superClass=ID)? '{' (varDecl)* (methodDecl)* '}'
    ;

varDecl
    : type name=ID ';'
    ;

methodDecl locals[boolean isPublic=false, boolean isStatic=false]
    : (name=PUBLIC {$isPublic=true;})? (STATIC {$isStatic=true;})?
        ( returnType=type name=ID '(' (param (',' param)*)? ')'
          '{' varDecl* stmt* returnStmt '}'
        | returnType=type name=MAIN '(' ID '[' ']' ID ')'
          '{' varDecl* stmt* '}'
        )
    ;
returnStmt
    : RETURN expr ';'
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
    | name=VOID { $isArray=false; $isVarargs=false; }
    ;

stmt
    : expr '=' expr ';'                                         #assignStmt
    | RETURN expr ';'                                         #returnStm
    | IF '(' cond=expr ')' thenStmt=simpleOrBlock (ELSE elseStmt=simpleOrBlock)? #ifStmt
    | WHILE '(' expr ')' stmt                                   #while
    | block                                                     #scopeStmt
    | expr ';'                                                #exprStmt
    | name=ID '=' expr ';'                                    #varDecls
    | name=ID '[' expr ']' '=' expr ';'                       #arrayAssign
    ;

block
    : '{' stmt* '}'
    ;

simpleOrBlock
    : stmt
    | block
    ;

expr
    : expr op='|' expr                                      #or
    | expr op=('*' | '/') expr                              #binaryExpr
    | expr op=('+' | '-') expr                              #binaryExpr
    | expr op=('<' | '<=' | '>' | '>=') expr                #binaryExpr
    | expr op='&&' expr                                     #binaryExpr
    | expr '[' expr ']'                                  #arrayAccess
    | expr '.' 'length'                                  #length
    | expr '.' name=ID '(' (expr (',' expr)*)? ')'       #methodCall
    | NEW INT '[' expr ']'                               #newIntArray
    | NEW name=ID '(' ')'                                #newObject
    | '!' expr                                           #not
    | '(' expr ')'                                       #paren
    | '[' (expr (',' expr)*)? ']'                        #array
    | value=INTEGER                                      #integer
    | value=TRUE                                         #boolean
    | value=FALSE                                        #boolean
    | name=ID                                            #var
    | THIS                                               #this
    ;
