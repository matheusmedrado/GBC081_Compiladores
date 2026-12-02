package tam;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * Executa uma listagem .tam.
 *
 * Uso: java tam.Main [--trace] [--pilha] arquivo.tam
 * A entrada do programa (getint) vem da entrada padrão. --trace mostra,
 * antes de cada instrução, o endereço, a instrução e a pilha; --pilha
 * mostra a pilha final depois do HALT. Sai com 1 em erro de execução.
 */
public class Main {

    public static void main(String[] args) throws IOException {
        boolean tracing = false;
        boolean showStack = false;
        String file = null;
        for (String arg : args) {
            if (arg.equals("--trace")) {
                tracing = true;
            } else if (arg.equals("--pilha")) {
                showStack = true;
            } else if (file == null) {
                file = arg;
            } else {
                file = null;
                break;
            }
        }
        if (file == null) {
            System.err.println("uso: java tam.Main [--trace] [--pilha] arquivo.tam");
            System.exit(2);
        }
        String listing = new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8);
        System.exit(execute(listing, readAll(System.in), tracing, showStack, System.out, System.err));
    }

    /** Roda e imprime a saída (e o rastro e a pilha, se pedidos). Devolve o código de saída. */
    public static int execute(String listing, String input, boolean tracing, boolean showStack,
                              PrintStream out, PrintStream err) {
        try {
            Machine.Result result = Machine.run(listing, input, tracing);
            if (tracing) {
                out.print(result.trace);
            }
            out.print(result.output);
            if (showStack) {
                out.println("pilha final: " + result.stackText());
            }
            return 0;
        } catch (TamError e) {
            out.flush();
            err.println(e.getMessage());
            return 1;
        }
    }

    public static String readAll(InputStream in) throws IOException {
        if (System.console() != null) {
            // Sem redirecionamento, não espera a entrada: o programa pode nem ler.
            return in.available() > 0 ? read(in) : "";
        }
        return read(in);
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int n;
        while ((n = in.read(chunk)) != -1) {
            buffer.write(chunk, 0, n);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }
}
