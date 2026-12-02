package compiler;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * O compilador completo: scanner, parser, identificação, tipos e geração
 * de código TAM.
 *
 * Uso: java compiler.Main [--run] [--trace] [--pilha] programa.txt [saida.tam]
 * Imprime o relatório da análise ("programa aceito" ou os erros e
 * "programa rejeitado"). Com o programa aceito, grava a listagem em
 * saida.tam (por padrão, o nome do programa com .tam), o código objeto da
 * TAM do livro ao lado, em saida.obj (java -cp Triangle-2.1.jar
 * TAM.Interpreter saida.obj), e, com --run, executa a listagem
 * no interpretador do projeto (tam.Main), lendo a entrada padrão. --trace
 * mostra o rastro da execução e --pilha a pilha final; os dois implicam
 * --run. Sai com 0 quando compila (e executa) sem erro, 1 com erro.
 */
public class Main {

    public static void main(String[] args) throws IOException {
        System.exit(run(args, null, System.out, System.err));
    }

    /** O main sem System.exit. input null: a entrada do programa vem da entrada padrão. */
    public static int run(String[] args, String input, PrintStream out, PrintStream err) throws IOException {
        boolean execute = false;
        boolean tracing = false;
        boolean showStack = false;
        String source = null;
        String target = null;
        for (String arg : args) {
            if (arg.equals("--run")) {
                execute = true;
            } else if (arg.equals("--trace")) {
                execute = true;
                tracing = true;
            } else if (arg.equals("--pilha")) {
                execute = true;
                showStack = true;
            } else if (source == null) {
                source = arg;
            } else if (target == null) {
                target = arg;
            } else {
                source = null;
                break;
            }
        }
        if (source == null) {
            err.println("uso: java compiler.Main [--run] [--trace] [--pilha] programa.txt [saida.tam]");
            return 2;
        }
        String text = new String(Files.readAllBytes(Paths.get(source)), StandardCharsets.UTF_8);
        Compiler.Result result = Compiler.compile(text);
        out.print(result.report);
        if (!result.compiled()) {
            return 1;
        }
        Path file = Paths.get(target != null ? target : withExtension(source, ".tam"));
        Path object = Paths.get(withExtension(file.toString(), ".obj"));
        Files.write(file, result.listing.getBytes(StandardCharsets.UTF_8));
        Files.write(object, tam.ObjectCode.assemble(result.listing));
        int instructions = result.listing.split("\n").length;
        out.println("código gerado: " + file + " (" + instructions + " instruções) e " + object);
        if (!execute) {
            return 0;
        }
        out.println("--- execução ---");
        String programInput = input != null ? input : tam.Main.readAll(System.in);
        return tam.Main.execute(result.listing, programInput, tracing, showStack, out, err);
    }

    private static String withExtension(String path, String extension) {
        int dot = path.lastIndexOf('.');
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return (dot > slash ? path.substring(0, dot) : path) + extension;
    }
}
