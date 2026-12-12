# NickDebug

Mod de cliente (Forge 1.8.9) para o **Bed Wars do Mush**. Mostra, numa janela dentro do jogo, quem está na sala antes da partida começar, para você decidir se pula a fila.

> Projeto não oficial. Sem relação com o Mush. Somente leitura: o mod não envia comandos, não move o personagem e não automatiza nenhuma ação.

## O que ele faz

- Detecta jogadores com `/nick`. O nome falso de um `/nick` não tem perfil na API do Mush e retorna 404.
- Mostra estatísticas de Bed Wars de cada jogador: nível, FKDR, winstreak e jogos.
- Marca jogadores fortes e contas novas.
- Dá um veredito da sala: **PULAR**, **ATENCAO**, **JOGAR** ou **CHECANDO**.
- Marca com `!` quem tem ban recente por trapaça. Passe o mouse para ver motivo e data.
- Mostra seu painel pessoal: nível, winstreak, FKDR, e vitórias, XP e níveis do dia.
- Avisa quando jogadores da sala estão no mesmo clã (e quando são do seu clã). Passe o mouse para ver os membros.
- **Blacklist:** lista de nicks que você quer evitar. Se um deles entrar na sala, o mod avisa na tela e toca um som, mesmo com a janela fechada. Fica salva em `config/nickdebug-blacklist.txt`.
- **Busca:** pesquisa qualquer nick dentro do jogo e mostra o perfil e os sinais (sem perfil, forte, conta nova, ban, clã, blacklist).

## Como usar

1. Instale o [Forge 1.8.9](https://files.minecraftforge.net/) (11.15.1.2318).
2. Baixe o `.jar` em **Releases** e coloque na pasta `.minecraft/mods`.
3. Entre no Mush e, na sala de espera, aperte **`[`** (ou digite `/nd`).
4. Aperte `[` de novo, **X** ou **ESC** para fechar. Fechar desliga a checagem.

A tecla pode ser trocada em Opções, Controles, categoria **NickDebug**.

Com a janela aberta você não consegue mexer o personagem. Use só na sala de espera e feche antes da partida.

## Como interpretar

| Status | Significado |
|---|---|
| `/NICK` | O nome não tem perfil no Mush. Provável `/nick`. |
| `FORTE` | Nível alto, FKDR alto ou winstreak alta. |
| `nova` | Conta criada há menos de 2 dias e sem partidas. |
| `ok` | Perfil normal. |
| `!` | Ban recente por trapaça na lista pública de punições. |

Os limites de "forte" e do veredito ficam no topo de `Checker.java`.

## Limitações

- **Heurística, não prova.** Um 404 na API é um bom sinal de `/nick`, mas não é garantia.
- **Bans:** a API só oferece uma lista geral das punições do mês, paginada, sem consulta por jogador. O mod lê só as páginas mais recentes (cerca de um dia). Bans antigos não aparecem. O rodapé mostra quantos bans foram lidos.
- **Entradas falsas:** a tab list do Mush tem entradas que não são jogadores (nome com 8 caracteres hexadecimais). O mod as ignora.
- **API sem suporte oficial para punições.** Pode mudar ou sair do ar.
- Em lobbies grandes (mais de 24 jogadores reais na tab list), o mod não checa.

## Uso da API

Usa os endpoints públicos documentados em
[Documentação: API - Mush](https://forum.mush.com.br/topic/149525/documentação-api-mush):

- `GET /api/player/{nome}`
- `GET /api/punishments?timerange=month&punishtype=ban`

A documentação avisa que uso indevido pode resultar em bloqueio. Por isso o mod usa cache de 15 minutos, poucas consultas em paralelo e atualiza a lista de bans no máximo a cada 10 minutos.

## Compilar

Requisitos: JDK 8 e o MDK do Forge 1.8.9.

```
.\gradlew setupDecompWorkspace
.\gradlew build
```

O jar sai em `build/libs`. Use o arquivo sem `-sources`.

## Aviso

Use por sua conta e risco. Leia as regras do servidor antes de usar qualquer mod de cliente. O autor não se responsabiliza por punições.

## Licença

[MIT](LICENSE). Os arquivos do MDK do Forge (`LICENSE-fml.txt`, `MinecraftForge-License.txt` e outros) mantêm as licenças originais.