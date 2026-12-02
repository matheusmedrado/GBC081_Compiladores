package compiler;

import codegen.CodeGen;
import codegen.CodeGenError;
import types.Analysis;

/**
 * As fases em sequência: análise (scanner, parser, identificação e tipos)
 * e, só com o programa aceito, a geração de código. Com erro em qualquer
 * fase, não há listagem.
 */
public final class Compiler {

    /** O que a compilação produziu. listing é null quando o programa não foi traduzido. */
    public static final class Result {
        /** As mensagens, uma por linha, terminando em "programa aceito" ou "programa rejeitado". */
        public final String report;
        public final String listing;

        Result(String report, String listing) {
            this.report = report;
            this.listing = listing;
        }

        public boolean compiled() {
            return listing != null;
        }
    }

    private Compiler() {
    }

    public static Result compile(String source) {
        Analysis analysis = Analysis.run(source);
        String report = analysis.report();
        if (!analysis.accepted()) {
            return new Result(report, null);
        }
        try {
            return new Result(report, CodeGen.generate(analysis.tree));
        } catch (CodeGenError e) {
            return new Result(report + "erro na geração de código: " + e.getMessage() + "\n", null);
        }
    }
}
