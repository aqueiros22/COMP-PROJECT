grammar Javamm;

@header {
    package pt.up.fe.comp2025;
}

CLASS : 'class' ;
INT : 'int' ;
PUBLIC : 'public' ;
RETURN : 'return' ;

INTEGER : [0-9] ;
ID : [a-zA-Z]+ ;

WS : [ \t\n\r\f]+ -> skip ;

program
    : (importDecl*) classDecl EOF
    ;

importDecl
    : 'import' name=ID ( '.' name=ID )* ';'
    ;

classDecl
    : CLASS name=ID ( 'extends' name=ID )?
        '{'
        ( varDecl)*
        (methodDecl)*
        '}'
    ;


varDecl
    : type name=ID ';'
    ;

type
    : name= INT
    | name= INT '[' ']'
    | name= INT '...'
    | 'boolean'
    | name= ID ;


methodDecl locals[boolean isPublic=false, boolean isStatic=false]
    : (name=PUBLIC {$isPublic=true;})? ('static' {$isStatic=true;})?
        (type name=ID
        '(' paramList? ')'
        '{' varDecl* stmt* name=RETURN expr ';' '}'
        | 'void' 'main' '(' 'String' '[' ']' ID ')'
        '{' varDecl* stmt* '}')
    ;
paramList
    : param (',' param)*
    ;

param
    : type name=ID
    ;

stmt
    : expr '=' expr ';' #AssignStmt //
    | name= RETURN expr ';' #ReturnStmt
    | 'if' '(' expr ')' stmt ('else' stmt)? #IfStmt //
    | 'while' '(' expr ')' stmt #WhileStmt //
    | '{' ( stmt )* '}' #BlockStmt //
    | expr ';' #ExprStmt //
    | name=ID '=' expr ';' #VarDeclStmt //
    | name=ID '[' expr ']' '=' expr ';' #ArrayAssignStmt //
    ;

expr
    : op= '|' expr
    | expr op= ('*' | '/') expr
    | expr op= ('+' | '-') expr
    | expr op= ('<' | '<=' | '>' | '>=') expr
    | expr op= '&&' expr
    | expr '[' expr ']'
    | expr '.' 'length'
    | expr '.' name=ID '(' (expr (',' expr)*)? ')'
    | 'new' 'int' '[' expr ']'
    | 'new' name=ID '(' ')'
    | '!' expr
    | '(' expr ')'
    | '[' (expr (',' expr)*)?']'
    | value= INTEGER
    | 'true'
    | 'false'
    | ID
    | 'this'
    ;


