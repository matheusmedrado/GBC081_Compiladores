package types;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import ast.Program;
import lexer.LexicalError;
import lexer.Scanner;
import parser.ParseResult;
import parser.Parser;
import parser.SyntaxError;
import visitor.IdentificationPass;
import visitor.TypeChecker;

/**
 * As fases até a análise contextual: scanner, parser, identificação e
 * verificação de tipos. accepted() é a porta da geração de código: com erro
 * de qualquer fase, o programa não segue. Aviso não bloqueia.
 *
 * No CP6 o relatório passou a incluir os erros léxicos, que o parser já
 * contava para rejeitar o programa mas a análise não mostrava.
 */
public final class Analysis {

    public final List<LexicalError> lexicalErrors;
    public final List<SyntaxError> syntaxErrors;
    public final Program tree;
    /** Erros de identificação e de tipo e avisos, ordenados pela linha. */
    public final List<Diagnostic> diagnostics;

    private Analysis(List<LexicalError> lexicalErrors, List<SyntaxError> syntaxErrors, Program tree,
                     List<Diagnostic> diagnostics) {
        this.lexicalErrors = lexicalErrors;
        this.syntaxErrors = syntaxErrors;
        this.tree = tree;
        this.diagnostics = Collections.unmodifiableList(diagnostics);
    }

    public static Analysis run(String source) {
        Scanner scanner = new Scanner(source);
        ParseResult parsed = new Parser(scanner).parse();
        if (!parsed.accepted()) {
            return new Analysis(scanner.getErrors(), parsed.errors, null, new ArrayList<Diagnostic>());
        }
        return of(parsed.tree);
    }

    /** Identificação e tipos sobre uma árvore já montada. */
    public static Analysis of(Program tree) {
        List<Diagnostic> all = new ArrayList<Diagnostic>();
        IdentificationPass identification = IdentificationPass.analyze(tree);
        for (String error : identification.errors()) {
            all.add(new Diagnostic(lineOf(error), error, false));
        }
        all.addAll(TypeChecker.check(tree).diagnostics());
        // Ordenação estável: na mesma linha, identificação antes de tipos, e
        // as mensagens de tipo na ordem do percurso (esquerda para a direita).
        Collections.sort(all, new Comparator<Diagnostic>() {
            @Override
            public int compare(Diagnostic a, Diagnostic b) {
                return Integer.compare(a.line, b.line);
            }
        });
        return new Analysis(new ArrayList<LexicalError>(), new ArrayList<SyntaxError>(), tree, all);
    }

    public boolean accepted() {
        if (tree == null || !lexicalErrors.isEmpty() || !syntaxErrors.isEmpty()) {
            return false;
        }
        for (Diagnostic d : diagnostics) {
            if (!d.warning) {
                return false;
            }
        }
        return true;
    }

    /**
     * Uma mensagem por linha e, no fim, "programa aceito" ou "programa
     * rejeitado". Os erros léxicos e sintáticos saem pela posição; no
     * empate, o léxico vem antes (como no parser.Main do CP3).
     */
    public String report() {
        StringBuilder out = new StringBuilder();
        int lexical = 0;
        int syntax = 0;
        while (lexical < lexicalErrors.size() || syntax < syntaxErrors.size()) {
            if (syntax == syntaxErrors.size()
                    || lexical < lexicalErrors.size() && !after(lexicalErrors.get(lexical), syntaxErrors.get(syntax))) {
                out.append(lexicalErrors.get(lexical++)).append('\n');
            } else {
                out.append(syntaxErrors.get(syntax++)).append('\n');
            }
        }
        for (Diagnostic d : diagnostics) {
            out.append(d.text).append('\n');
        }
        out.append(accepted() ? "programa aceito" : "programa rejeitado").append('\n');
        return out.toString();
    }

    private static boolean after(LexicalError a, SyntaxError b) {
        return a.line != b.line ? a.line > b.line : a.column > b.column;
    }

    /** "linha 12: ..." → 12. As mensagens da identificação sempre começam assim. */
    private static int lineOf(String message) {
        try {
            int colon = message.indexOf(':');
            return Integer.parseInt(message.substring("linha ".length(), colon));
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
