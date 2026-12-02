# Checkpoint 6: gerador de código (compilador completo)

O compilador completo: scanner (CP1), parser (CP2), AST (CP3), identificação (CP4), verificação de tipos (CP5) e, agora, geração de código para a TAM e um interpretador para executá-la.

```
cp6-Matheus-Christian/
  log-uso-ia.md          o registro do uso de ferramentas de IA no checkpoint
  gerador-design.md      os esquemas de código e as decisões do gerador (double, string, E/S, main)
  tipos-design.md escopo-design.md ast-design.md gramatica-first-follow.md   os documentos do CP2 ao CP5
  testa-triangle.sh      roda os programas no interpretador da TAM do livro e compara com o nosso
  apresentacao/          os cinco programas da apresentação, as listagens .tam, o código objeto .obj e as saídas esperadas
  src/codegen/           CodeGen (o Visitor), Emitter e Label (Aula 16), StringPool, Literals
  src/tam/               o interpretador da TAM (Machine), o seu main e o código objeto da TAM do livro (ObjectCode)
  src/compiler/          o compilador completo (Compiler) e o seu main
  src/symbols/           a tabela do CP4; StandardEnvironment (E/S) e o deslocamento no Symbol
  src/types/ src/visitor/ src/ast/ src/parser/ src/lexer/   as fases do CP1 ao CP5
  test/geracao/          os programas de teste do gerador
  test/esperado-geracao/ a saída e a pilha final esperadas (.saida) e algumas listagens (.tam)
  test/codegen/          CodeGenTest: Emitter, interpretador, programas e apresentação
  test/...               as suítes do CP1 ao CP5
  test/saida-testes.txt  a saída da última execução das sete suítes
  test/saida-triangle.txt a saída da última execução de testa-triangle.sh
```

## Compilar e rodar

Precisa só do JDK (testado com o 17 e o 21; o código-fonte compila a partir do Java 8, os testes usam lambda). Na pasta `cp6-Matheus-Christian`:

```
javac -encoding UTF-8 -d out src/*/*.java test/*/*.java
java -cp out compiler.Main --run apresentacao/5-funcao-main.txt
```

`compiler.Main` imprime o relatório da análise. Com o programa aceito, grava ao lado da fonte a listagem (`apresentacao/5-funcao-main.tam`) e o código objeto da TAM do livro (`apresentacao/5-funcao-main.obj`) e, com `--run`, executa a listagem no interpretador do projeto. Opções:

```
java -cp out compiler.Main [--run] [--trace] [--pilha] programa.txt [saida.tam]
java -cp out tam.Main [--trace] [--pilha] programa.tam
```

`--trace` mostra, antes de cada instrução, o endereço, a instrução e a pilha; `--pilha` mostra a pilha final depois do `HALT`. A entrada do programa (`getint`) vem da entrada padrão: `echo "41 5 21" | java -cp out compiler.Main --run test/geracao/g12_entrada.txt`. Os dois mains saem com 0 em sucesso e 1 em erro (de compilação ou de execução).

### No interpretador da TAM do professor

O `.obj` é o formato de `TAM.Instruction` das Triangle Tools 2.1 (Watt e Brown), o interpretador que o professor indicou: quatro `int` por instrução (`op`, `r`, `n`, `d`). Com o `Triangle-2.1.jar` baixado de https://www.dcs.gla.ac.uk/~daw/books/PLPJ/Triangle-2.1.jar (a página de software é https://www.dcs.gla.ac.uk/~daw/books/PLPJ/software.html; a licença não deixa pôr o jar no repositório):

```
java -cp Triangle-2.1.jar TAM.Interpreter apresentacao/5-funcao-main.obj
java -cp Triangle-2.1.jar TAM.Disassembler apresentacao/5-funcao-main.obj
./testa-triangle.sh caminho/Triangle-2.1.jar
```

O interpretador do livro imprime um cabeçalho antes da saída do programa e `Program has halted normally.` no fim. `testa-triangle.sh` roda os 16 programas que geram código (os de `test/geracao/` e os dois da apresentação) nos dois interpretadores e confere que a saída é a mesma; o resultado está em `test/saida-triangle.txt`. A TAM do livro tem palavras de 16 bits (`-32767..32767`, `add`, `sub` e `mult` falham fora disso) e 1024 palavras de memória; o nosso interpretador segue os mesmos limites, para que um programa que estoura num estoure no outro.

## Programas da apresentação

| Programa | O que mostra | Saída esperada |
|---|---|---|
| `apresentacao/1-erro-lexico.txt` | dois erros léxicos (escape inválido em `char` e em `string`), na mesma passada | `esperado/1-erro-lexico.txt` |
| `apresentacao/2-erro-sintatico.txt` | dois erros sintáticos (falta `;`, falta `)`), com recuperação em modo pânico | `esperado/2-erro-sintatico.txt` |
| `apresentacao/3-erro-semantico.txt` | redeclaração, não declarado, inicialização, argumento e condição com tipo errado | `esperado/3-erro-semantico.txt` |
| `apresentacao/4-variaveis-main.txt` | globais e locais dos cinco tipos, com e sem inicializador, bloco interno, e o `main` | `esperado/4-variaveis-main.txt` |
| `apresentacao/5-funcao-main.txt` | a função `quadrado` e o `main` que a chama | `esperado/5-funcao-main.txt` e a listagem escrita à mão, `esperado/5-funcao-main.tam` |

Cada saída esperada é o que `java -cp out compiler.Main --pilha apresentacao/X.txt` imprime, menos a linha `código gerado`. Os programas com erro são rejeitados e não geram listagem. Por que não há um programa com os três erros juntos está na seção 8 de `gerador-design.md`: a análise contextual só roda sobre a árvore de um programa sem erro léxico nem sintático.

```
java -cp out compiler.Main apresentacao/3-erro-semantico.txt
java -cp out compiler.Main --pilha apresentacao/4-variaveis-main.txt
java -cp out compiler.Main --trace apresentacao/5-funcao-main.txt
```

## A linguagem no CP6

A gramática é a mesma do CP2. O programa começa pelo procedimento `void main()`. A entrada e a saída são os procedimentos predefinidos `putint`, `putchar`, `putbool`, `putdouble`, `putstr`, `puteol` e a função `getint()` (seção 3 de `gerador-design.md`).

```
int quadrado(int n) {
    return n * n;
}

void main() {
    putint(quadrado(7));
    puteol();
}
```

## Onde fica cada esquema

| Esquema (Aulas 16 a 18) | No código |
|---|---|
| expressões, primitivas, conversão `int → double` | `CodeGen.visitBin`, `visitUnary`, `visitLiteral`, `visitId`, `value` |
| `&&` e `\|\|` em curto-circuito | `CodeGen.logic` |
| declaração, atribuição, bloco | `visitVar`, `visitAssign`, `visitBlock` |
| `if` e `while`, com backpatching | `visitIf`, `visitWhile`, `Emitter.emitJump` e `place` |
| declaração de função, parâmetros, `RETURN(n) d` | `visitFuncDecl`, `visitReturn` |
| chamada e função como comando (`POP(0) 1`) | `CodeGen.call`, `visitCallStmt` |
| E/S e biblioteca | `CodeGen.predefined`, `emitLibrary` e `symbols.StandardEnvironment` |
| o programa e o `main` | `visitProgram`, `entryPoint` |

## Testes

```
java -cp out codegen.CodeGenTest
java -cp out types.TypeRulesTest
java -cp out types.TypeCheckTest
java -cp out symbols.SymbolTableTest
java -cp out symbols.IdentificationTest
java -cp out parser.ParserTest
java -cp out lexer.ScannerTest
```

Cada suíte sai com código 1 se algum teste falhar. `CodeGenTest` confere o `Emitter` (backpatching, rótulo sem `place`, formato da listagem), o interpretador com os exemplos da Aula 15 (`sub`, `div` e `mod` com negativos, `POP(1) 2`, `eq`, `getint`, `CALL` e `RETURN`) e os limites da TAM do livro (estouro de 16 bits, memória de 1024 palavras), o código objeto instrução por instrução, o `*` e o `/` de `double` perto dos limites e, para cada programa abaixo, a saída e a pilha final; em quatro deles, também a listagem inteira, escrita à mão.

| Programa | O que trava |
|---|---|
| `g01_dif.txt` | argumentos assimétricos: `a` em `-2[LB]`, `b` em `-1[LB]` (listagem) |
| `g02_fat.txt` | recursão, `CALL(SB) 1[CB]` de dentro do corpo (listagem) |
| `g03_procedimento.txt` | procedimento, `RETURN(0) 1` no fim e no `return` do meio |
| `g04_funcao_comando.txt` | função como comando: `POP(0) 1`, pilha final só com a global (listagem) |
| `g05_while.txt` | o laço da Aula 15, com o teste no fim (listagem) |
| `g06_if_else.txt` | `if`, `else if` e `else` |
| `g07_curto_circuito.txt` | o lado direito de `&&`/`\|\|` não roda (divisão por zero evitada, chamada não feita) |
| `g08_blocos.txt` | blocos aninhados, nomes escondidos e `POP(0) s` |
| `g09_double.txt` | ponto fixo: conversões, `*` e `/` (rotinas `multfixo` e `divfixo`), negativos, comparações, `putdouble` |
| `g10_string.txt` | literais no início da pilha, string como argumento e retorno, `putstr` |
| `g11_char_int.txt` | `char` como código, `putchar`, `-7 / 2` e `-7 % 2` |
| `g12_entrada.txt` | `getint`, também como comando |
| `g13_globais.txt` | inicializador global que chama função; a pilha final tem as globais |
| `g14_return_laco.txt` | `return` de dentro de laço e bloco |
| `g15_sem_main.txt` | sem `void main()`: aceito pela análise, sem listagem |

As saídas e as listagens esperadas foram escritas à mão a partir dos esquemas de `gerador-design.md`, antes de rodar.

### Regressão

As suítes do CP1 ao CP5 continuam passando sem mudança nas saídas esperadas. Três mudanças tocam as fases anteriores: a identificação declara o ambiente padrão e grava o símbolo em cada declaração; `Symbol.displacement` passou a ser usado; e `Analysis.report()` passou a mostrar os erros léxicos, que antes rejeitavam o programa sem aparecer no relatório.
