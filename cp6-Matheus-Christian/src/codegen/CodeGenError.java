package codegen;

/** Programa aceito pela análise que o gerador não consegue traduzir (sem main, literal fora da palavra). */
public class CodeGenError extends RuntimeException {

    public CodeGenError(String message) {
        super(message);
    }
}
