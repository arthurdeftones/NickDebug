# NickDebug

Um mod de cliente para o Bed Wars do Mush, feito para Minecraft 1.8.9 com Forge.

[Download](https://github.com/arthurdeftones/NickDebug/releases) · [Histórico de versões](CHANGELOG.md)

![Perfil pessoal no NickDebug](docs/screenshots/profile.png)

O NickDebug surgiu de uma ideia bem simples: conseguir conhecer melhor os jogadores da sala antes de uma partida começar, sem ter que pesquisar cada nick separadamente.

Com o tempo, fui acrescentando coisas que também sentia falta fora da fila. Hoje, além de consultar os jogadores da sala, é possível acompanhar o próprio perfil, comparar contas e observar a evolução das estatísticas sem sair do jogo.

## Sala, busca e blacklist

![Painel de jogadores da sala](docs/screenshots/room.png)

A aba **Sala** reúne os jogadores presentes na fila e mostra nível, FKDR, winstreak, quantidade de partidas, clã e tipo de conta (original ou pirata). O painel destaca contas novas, jogadores com estatísticas altas, possíveis nicks ocultos e membros de um mesmo clã. Também sinaliza punições recentes encontradas na lista pública consultada pelo mod.

O resumo da sala serve como referência, não como garantia de quem está do outro lado. Um perfil não encontrado pode indicar o uso de `/nick`, mas isso, por si só, não confirma a identidade de ninguém.

Na aba **Busca**, é possível consultar um jogador pelo nickname, mesmo que ele não esteja na sala. A **Blacklist** é uma lista pessoal de jogadores: quando um nome cadastrado aparece na sala, o mod emite um aviso visual e sonoro, inclusive com a janela fechada.

## Perfil

O perfil é a parte do mod que mais mudou desde as primeiras versões. A ideia é ter um espaço para acompanhar o que acontece com a sua conta ao longo do tempo, não apenas olhar os números acumulados.

| Seção | O que você encontra |
| --- | --- |
| Resumo | Skin em 3D, rank, clã, tipo de conta, nível, XP restante, vitórias, derrotas, partidas, abates finais, camas quebradas, proporções e progresso do dia. |
| Objetivos | Calculadora de FKDR, WLR, KDR e BBLR, com possibilidade de considerar derrotas, mortes ou camas perdidas futuras. |
| Evolução | Histórico das quatro proporções em gráficos de 7, 30 ou 90 dias. |
| Metas | Objetivos próprios de vitórias, XP, nível, abates finais e camas quebradas, com barras de progresso. |
| Comparar | Comparação entre dois perfis, com skins, estatísticas lado a lado e um placar. |
| Recordes | Maior winstreak, melhores resultados diários, maiores proporções observadas e melhor taxa de vitórias registrada em um dia com pelo menos dez partidas observadas. |

### Comparação de perfis

![Comparação de dois jogadores](docs/screenshots/comparison.png)

Basta informar o nick de outro jogador. O painel compara nível, vitórias, abates finais, WLR, FKDR e camas quebradas. Cada vantagem em uma dessas métricas vale um ponto; empates e valores indisponíveis não pontuam. É uma comparação dos números, não um veredito sobre a habilidade de alguém.

### Evolução e metas

![Gráfico de evolução das estatísticas](docs/screenshots/progress.png)

![Metas pessoais e progresso](docs/screenshots/goals.png)

Os registros são guardados localmente, por conta. O histórico começa a ser construído conforme o mod consulta o seu perfil; ele não recupera estatísticas antigas que nunca foram registradas. Alguns recordes, como a maior winstreak, também aproveitam os valores disponíveis no perfil do Mush.

Para quem não está familiarizado com as siglas:

- **KDR:** abates / mortes.
- **FKDR:** abates finais / mortes finais.
- **WLR:** vitórias / derrotas.
- **BBLR:** camas quebradas / camas perdidas.

## Aparência

Há três temas disponíveis: **Obsidiana**, **Aurora** e **Bronze**. A escolha fica salva entre as sessões. A visualização do personagem também tem uma opção para exibir ou ocultar a capa, sem alterar sua aparência durante o jogo.

## Instalação

É necessário utilizar **Minecraft 1.8.9, Forge 11.15.1.2318 e Java 8**.

1. Baixe o arquivo `.jar` na página de [Releases](https://github.com/arthurdeftones/NickDebug/releases).
2. Coloque-o na pasta `mods` da sua instalação do Forge. Caso já utilize o NickDebug, retire o JAR anterior.
3. Entre no Mush e pressione `[` ou digite `/nd` para abrir a janela.

O atalho pode ser alterado no menu de controles do Minecraft. Para fechar a janela, utilize a mesma tecla, `Esc` ou o botão X. A janela bloqueia os movimentos do personagem enquanto estiver aberta; feche-a antes de começar a jogar.

## Compilando o projeto

Para quem quiser modificar o código, o projeto utiliza o MDK do Forge 1.8.9 e JDK 8. Com o Java correto configurado, execute na raiz do repositório (Windows):

```powershell
.\gradlew setupDecompWorkspace
.\gradlew clean build
```

O primeiro comando é necessário ao preparar um workspace novo. O JAR compilado fica em `build/libs/`. Utilize o arquivo que não termina em `-sources.jar`.

## Algumas observações

O NickDebug é um projeto independente, sem associação oficial com o Mush ou a Mojang. O mod consulta informações e exibe avisos locais; não controla o personagem nem envia comandos automaticamente ao servidor.

As estatísticas podem ficar temporariamente indisponíveis ou desatualizadas. Os sinais da sala são indicativos, e a consulta de punições não cobre todo o histórico de um jogador. Consulte as regras do servidor antes de usar qualquer mod de cliente.

Se encontrar algum problema ou quiser sugerir algo, fique à vontade para abrir uma [issue](https://github.com/arthurdeftones/NickDebug/issues).

## Licença

O código do NickDebug é distribuído sob a [licença MIT](LICENSE.txt). Os componentes do Forge e demais arquivos de terceiros mantêm suas licenças e créditos originais.
