# Cajuz TV: homologação na TCL

## Biblioteca de canais · 1.4.1-alpha3 / build 34

- Na Home, abra a biblioteca pelo ícone de TV ao lado da busca. O OK longo na TV ao vivo também abre a biblioteca.
- Percorra Todos/Favoritos, País, Categoria e Lista. Faça uma busca pelo número de um canal; abra a busca da Home separadamente e confirme que o filtro da biblioteca não vazou para ela.
- Numa lista com mais de uma fileira, use ↓ da última coluna para uma fileira final incompleta. Confirme que o foco não sai da grade.
- Abra um canal com OK e volte do player: a seleção deve continuar no mesmo canal. Com OK longo, teste adicionar/remover favorito, ocultar e consultar o guia do canal. O guia usa a programação já carregada; configuração e importação de EPG continuam no fluxo existente.
- Teste claro/escuro, lista vazia, 11 mil canais e uma instalação sobre a alpha2 sem desinstalar. Valide favoritos, numeração, listas e o launcher após reiniciar a TCL.
- A migração não altera identificador, chave de assinatura, formato dos dados, motor do player nem configuração do launcher. As telas administrativas ainda fazem parte de uma etapa posterior.

## Referência histórica: checklist do 1.0.0-rc2

O conteúdo abaixo é histórico. Os dados de versão e assinatura atuais estão em [DISTRIBUICAO.md](DISTRIBUICAO.md).

# Checklist de homologação 1.0.0-RC2
Estado inicial: testes físicos não realizados.
| Caso | Resultado exigido |
|---|---|
| Instalação limpa e primeira abertura | Home funcional, nenhum crash |
| Navegação D-pad e OK longo | Foco perceptível, retorno previsível, menu recolhível |
| Importar M3U por URL e arquivo | Listas válidas carregadas; falha não apaga dados anteriores |
| Desativar e reativar lista | Preferências e dados preservados |
| Ocultar individualmente, por país e categoria | Canais ausentes da Home, guia e busca; restauração funciona |
| Duplicatas e fontes alternativas | Emissoras regionais distintas; fallback sem loop |
| Último canal | Reabre conforme opção; não reabre ocultos |
| Abrir streaming e retornar | Player IPTV não fica ativo em segundo plano |
| XMLTV e GZ | Guia atual e próximo, IDs manuais, cache preservado após falha |
| Configuração celular | QR local, token expira, aprovação TV, sessão termina ao sair |
| Filmes, séries, apps | Recomendações reais, abrir serviços instalados, pin/reordenar |
| Televisão de baixa memória | Navegar por lista grande sem travamento; medir memória e tempo |
| Atualização assinada | Preserva preferências usando o mesmo certificado |
| Retorno ao launcher original | Procedimento funcional no modelo avaliado |
## Pendências para estável
- Homologação física em pelo menos dois modelos representativos.
- Assinatura permanente configurada e teste de atualização.
- Coleta externa IPTV-ORG EPG validada e fontes adicionais verificadas.
- Validar exportação e restauração RC2 na TV, incluindo arquivo inválido, cancelamento e preservação de favoritos; migração SQLite pendente.
- Medições de memória e reprodução contínua; teste de rede local.
- Listas adicionais do repositório Ramys não estão pré-configuradas; validar disponibilidade e direitos, formato e tamanho.
Não publicar como versão estável antes de resolver pendências críticas.

## Gaveta do Muse · 1.4.1-alpha4 (build 35)

1. No atalho superior “Todos os apps”, abra com OK, navegue até outra linha e pressione Voltar. O foco deve voltar ao atalho superior.
2. Repita pelo card “Todos os apps” na fileira inferior. O foco agora deve voltar ao card.
3. Em uma pasta, Voltar mantém o foco na pasta; o segundo Voltar fecha a gaveta. Em um app, segure OK para fixar/desafixar. Confira o selo na gaveta e a mudança na Home.
4. Teste abrir e voltar de um app, além de tema claro/escuro. Na gaveta, as teclas numéricas ou de canal não devem trocar o canal.
5. Confira que a busca, a biblioteca IPTV e o retorno do player continuam funcionando. Validação de APK/assinatura é separada da homologação física na TCL.


## Recentes do Muse · 1.4.1-alpha5 (build 36)

- Abrir A e B pela gaveta. Em Recentes deve aparecer B, depois A. Reabrir A deve mover A para o topo sem duplicar.
- Ao voltar de A, reencontrar A selecionado dentro dos Recentes. Voltar uma vez foca a pasta; novamente foca o atalho de origem. Repetir pelo topo e pelo card Todos os apps.
- Fechar a gaveta durante o carregamento e reabri-la normalmente: não deve entrar sozinho nos Recentes.
- O histórico é local e mostra apenas aberturas pelo Cajuz. A ordem da fileira, os fixados, a busca e o player não devem mudar. Nenhum atalho novo na Home.

## Listas IPTV · 1.4.1-alpha6 (build 37)

1. Abrir Configurações → Canais e listas → Listas. Cada linha contém o estado e a quantidade de canais da fonte.
2. Abrir duas listas diferentes pelo controle (OK abre detalhes, não muda o estado). Ativar ambas, se apropriado para a biblioteca de teste, e verificar se continuam ativas. Apertar Voltar de cada detalhe deve focar a mesma lista.
3. Na última lista ativa, selecionar Desativar. O foco inicial deve ficar em Manter ativa. Usar Voltar para cancelar. Confirmar num ambiente de teste, conferir o aviso de nenhuma ativa e reativar sem reimportar.
4. Abrir Renomear ou Editar link; digitar e cancelar. Nome/link e seleções não devem mudar. Testar Adicionar por link e pelo seletor, e conferir retorno.
5. Voltar até Configurações e a Home, conferindo o foco no atalho de origem. Conferir Visibilidade, Guia e Backup existentes (fora da migração) e o player. Repetir a homologação dos Recentes da alpha5.

Revisão: tentar ativar uma fonte vazia com link inválido não deve ativá-la. Voltar do teclado/seletor sem confirmar deve devolver o foco ao controle de origem. Ao remover uma fonte de teste, o foco deve ir para a vizinha, ou para Adicionar lista quando não restar nenhuma.

## Visibilidade · 1.4.1-alpha7 (build 38)

- Em Configurações → Canais e listas → Visibilidade, entrar em Filtros e escolher país, categoria ou lista ativa. Voltar deve preservar o ponto de entrada.
- Usar Buscar com e sem acentos, por nome ou número de cinco dígitos. Conferir mensagem quando não há resultados.
- OK em um canal abre opções, sem mudar nada. Escolher Ocultar (ou Reexibir) explicitamente. Em Todos, o foco volta ao mesmo canal; se ele saiu do recorte escolhido, fica em um vizinho. Desfazer deve recompor a regra/visibilidade anterior.
- Segurar OK para iniciar seleção ou usar Selecionar em lote. Cancelar a confirmação não deve alterar canais. Ao confirmar, confira que favoritos, números e guias permanecem.
- Alterar regra de país/categoria de teste: a prévia deve indicar os canais abrangidos e uma exceção individual deve permanecer. Voltar uma vez encerra a seleção em lote; voltar novamente retorna à tela anterior.

## Administração do Guia e gaveta · 1.4.1-alpha8 (build 39)

- Abrir Configurações → Canais e listas → Guia (EPG). Conferir a situação da fonte compartilhada e das fontes por lista, incluindo uma sem guia; nenhum link privado aparece na tela inicial.
- Entrar em uma fonte, abrir e cancelar o teclado ou seletor. O foco deve voltar à ação usada. Voltar do detalhe deve preservar a fonte escolhida.
- Alternar intervalo, voltar à tela e confirmar a preferência. Com dados de teste, atualizar uma fonte válida e confirmar a hora de atualização; se o próximo link falhar, o último guia válido deve permanecer.
- Abrir Ver programação e voltar à tela do Guia; conferir associação e horários no player sem alterar listas, números, favoritos ou regras de visibilidade.
- Na raiz da gaveta, conferir 0, 1 e mais de um recente; a pasta normal não muda e o selo Fixado deve continuar só nos apps fixados. Repetir os dois retornos de foco com controle.

## Backup e restauração · 1.4.1-alpha9 (build 40)

- Com o controle, abra Configurações → Backup e restauração e também Canais e listas → Backup e restauração. Cancele o seletor de cada ação; o foco deve voltar ao botão que abriu.
- Em um perfil de teste, confira um arquivo sintético válido de cada escopo: launcher, IPTV e completo. Compare as contagens de entradas e o texto do que é preservado. Arquivos incompletos ou inválidos não entram na etapa de restauração.
- Conferir um arquivo não altera a biblioteca. Em Restaurar deste arquivo, confirme que Manter dados atuais tem o primeiro foco. Pressione OK ou Voltar nesse estado e confira que a seleção retorna a Restaurar deste arquivo, sem aplicar nada.
- Teste restauração efetiva apenas em um perfil descartável, com dados sintéticos. Nunca use uma biblioteca de produção para homologar.
- A data de exportação indica que a escrita foi concluída neste dispositivo. Não garante que o arquivo continua no lugar nem que foi conferido.

## Retorno do player · 1.4.1-alpha10 (build 41)

- Abra tela cheia a partir do terceiro favorito. Volte usando a tecla e depois o botão Voltar do player. O foco deve voltar ao favorito original, inclusive após zapear. Com controles abertos, a tecla Voltar primeiro fecha os controles.
- Na Busca e na Biblioteca da Home, aplique filtros, abra um resultado depois da primeira fileira e volte. Os filtros e o canal de origem continuam selecionados. Uma segunda volta fecha a sobreposição.
- Em perfil de teste e com dados sintéticos, retire o canal original durante uma atualização. A tela deve explicar a indisponibilidade e levar o foco a uma ação segura, sem abrir outro canal automaticamente.
- Teste os números do controle durante a reprodução, o retorno de diálogos e a gaveta novamente. Não confunda aprovação no CI com o teste na TCL.

## Continuar assistindo · 1.4.1-alpha11 (build 42)

- Em modo Sem reprodução automática, assista a um canal até carregar, feche o Cajuz TV e abra de novo. O foco começa no destaque, com nome e número do canal. Não deve haver vídeo/áudio antes de OK. Um OK abre o mesmo canal em tela cheia; Voltar retorna ao destaque.
- Navegue pelos Favoritos antes de apertar OK no modo manual. Só mudar o foco não inicia um canal. As teclas de canal/número e OK no favorito continuam sendo escolhas explícitas.
- Em um perfil descartável, cubra: sem canais (OK abre Listas), sem histórico (OK abre a Biblioteca), último canal oculto (aviso, sem nome/art antigo, OK abre Biblioteca sem tocar outro). Confira que o card nunca cita um programa inexistente.
- Em perfil de teste com preferências explícitas Prévia e Tela cheia (Configurar pelo celular), confirme que ambas retomam apenas o último canal disponível e que o formulário mostra a opção configurada.
- Antes do primeiro OK, teste Esquerda e Direita no destaque: não deve iniciar nenhum canal. Segurar OK no destaque de Continuar deve ter a mesma ação que um OK curto.
