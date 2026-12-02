package codegen;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import ast.Assign;
import ast.Bin;
import ast.Block;
import ast.Call;
import ast.CallStmt;
import ast.Decl;
import ast.Expr;
import ast.FuncDecl;
import ast.Id;
import ast.If;
import ast.Literal;
import ast.Param;
import ast.Program;
import ast.Return;
import ast.StmtNode;
import ast.TypeNode;
import ast.Unary;
import ast.Var;
import ast.VarDecl;
import ast.While;
import visitor.Visitor;

/**
 * Pré-passada que junta os literais string do programa, sem repetição, na
 * ordem do texto. O gerador os põe no início da pilha, antes das globais,
 * porque precisa saber quantas palavras eles ocupam antes de dar o
 * endereço da primeira variável global.
 */
final class StringPool implements Visitor<Void> {

    private final Set<String> values = new LinkedHashSet<String>();

    static List<String> collect(Program program) {
        StringPool pool = new StringPool();
        program.accept(pool);
        return new ArrayList<String>(pool.values);
    }

    @Override
    public Void visitProgram(Program node) {
        for (Decl declaration : node.declarations) {
            declaration.accept(this);
        }
        return null;
    }

    @Override
    public Void visitVarDecl(VarDecl node) {
        for (Var variable : node.variables) {
            variable.accept(this);
        }
        return null;
    }

    @Override
    public Void visitVar(Var node) {
        if (node.initializer != null) {
            node.initializer.accept(this);
        }
        return null;
    }

    @Override
    public Void visitFuncDecl(FuncDecl node) {
        node.body.accept(this);
        return null;
    }

    @Override
    public Void visitParam(Param node) {
        return null;
    }

    @Override
    public Void visitTypeNode(TypeNode node) {
        return null;
    }

    @Override
    public Void visitBlock(Block node) {
        for (StmtNode statement : node.statements) {
            statement.accept(this);
        }
        return null;
    }

    @Override
    public Void visitAssign(Assign node) {
        node.value.accept(this);
        return null;
    }

    @Override
    public Void visitCallStmt(CallStmt node) {
        node.call.accept(this);
        return null;
    }

    @Override
    public Void visitIf(If node) {
        node.condition.accept(this);
        node.thenBranch.accept(this);
        if (node.elseBranch != null) {
            node.elseBranch.accept(this);
        }
        return null;
    }

    @Override
    public Void visitWhile(While node) {
        node.condition.accept(this);
        node.body.accept(this);
        return null;
    }

    @Override
    public Void visitReturn(Return node) {
        if (node.value != null) {
            node.value.accept(this);
        }
        return null;
    }

    @Override
    public Void visitBin(Bin node) {
        node.left.accept(this);
        node.right.accept(this);
        return null;
    }

    @Override
    public Void visitUnary(Unary node) {
        node.operand.accept(this);
        return null;
    }

    @Override
    public Void visitId(Id node) {
        return null;
    }

    @Override
    public Void visitCall(Call node) {
        for (Expr argument : node.arguments) {
            argument.accept(this);
        }
        return null;
    }

    @Override
    public Void visitLiteral(Literal node) {
        if (node.kind.equals("string")) {
            values.add(Literals.string(node.value));
        }
        return null;
    }
}
