package tam;

/** Erro na montagem da listagem ou em tempo de execução, com o CP e a pilha. */
public class TamError extends RuntimeException {

    public TamError(String message) {
        super(message);
    }
}
