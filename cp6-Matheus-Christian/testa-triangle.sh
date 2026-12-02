#!/bin/sh
# Roda os programas de test/geracao e da apresentação no interpretador da
# TAM do livro (Triangle Tools 2.1, fornecido pelo professor) e compara a
# saída com a do interpretador do projeto (tam.Main).
#
# Uso, depois de compilar em out/ (ver README):
#   ./testa-triangle.sh caminho/Triangle-2.1.jar
# O jar não vem no repositório (a licença não permite redistribuir):
#   https://www.dcs.gla.ac.uk/~daw/books/PLPJ/software.html
if [ $# -ne 1 ] || [ ! -f "$1" ]; then
    echo "uso: $0 caminho/Triangle-2.1.jar" >&2
    exit 2
fi
jar=$1
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
total=0
iguais=0
for fonte in test/geracao/*.txt apresentacao/4-variaveis-main.txt apresentacao/5-funcao-main.txt; do
    nome=$(basename "$fonte" .txt)
    entrada=/dev/null
    [ -f "test/geracao/$nome.entrada" ] && entrada="test/geracao/$nome.entrada"
    if ! java -cp out compiler.Main "$fonte" "$dir/$nome.tam" > /dev/null 2>&1; then
        echo "--      $nome (sem listagem: o programa não tem void main)"
        continue
    fi
    total=$((total + 1))
    java -cp out tam.Main "$dir/$nome.tam" < "$entrada" > "$dir/$nome.projeto" 2>&1
    java -cp "$jar" TAM.Interpreter "$dir/$nome.obj" < "$entrada" > "$dir/$nome.livro" 2>&1
    # A saída do livro: o cabeçalho, a do programa, uma linha vazia e o estado final.
    estado=$(grep -m 1 '^Program has' "$dir/$nome.livro")
    sed '1d;/^Program has/,$d' "$dir/$nome.livro" | sed '$d' > "$dir/$nome.livro.saida"
    if [ "$estado" = "Program has halted normally." ] && cmp -s "$dir/$nome.projeto" "$dir/$nome.livro.saida"; then
        iguais=$((iguais + 1))
        echo "igual   $nome"
    else
        echo "DIFERE  $nome ($estado)"
        diff "$dir/$nome.projeto" "$dir/$nome.livro.saida" | sed 's/^/        /'
    fi
done
echo
echo "$total programas, $iguais com a mesma saída nos dois interpretadores"
[ "$iguais" -eq "$total" ]
