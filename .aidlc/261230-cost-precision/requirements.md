# Precisão dos custos de modelo

## Original request
"alguns valores de custos de api de modelo ficam 0,00 apesar de ter um custo, pois a precisão atual nao pega valores menores que isso. Notei isso na parte de custos da configuração. Precisamos aumentar a precisão para valores de uso de modelo, pois podem ser menores que 0,00."

## Requisitos
- R1: um custo maior que zero nunca aparece como "0,00".
- R2: um custo exatamente zero continua "0,00".
- R3: totais somam os valores exatos, sem arredondar antes.
- R4: a mesma regra em todos os lugares que mostram custo de modelo.
