# Ghost Radio · Mitz 7k

Um "WhatsApp" de personagens com IA. Cada contato é uma personagem com personalidade, memórias, tema e motor próprios.

## Instalar
- Link fixo do último build: **Releases › Ghost Radio (último build) › GhostRadio.apk**
  (ou aba **Actions** › último build › artefato `GhostRadio-apk`).
- Assinado com a mesma chave do HEX·CORE: as próximas versões atualizam por cima.

## Primeiro uso
1. ⚙ **Ajustes**: cola a chave do Gemini (Google AI Studio) e, se quiser reserva, a do Groq.
2. Confere o **limite diário** de cada um (no AI Studio e no console da Groq) e preenche.
3. Escreve **Meu perfil** e **Teu nome**.
4. Na lista, **+** cria um contato: nome, foto, *Sobre mim* (instruções da personagem), memórias, motor, tema.

## Como funciona por baixo
- **Sinal** = cota do dia. Zera à meia-noite do Pacífico (o app mostra a hora local).
- **Quando o sinal acaba**: *Descansa* (se despede e sai), *Reserva* (inventa desculpa e continua no outro motor) ou *Aleatório* (sorteio diário com a chance que tu escolher).
- Ela volta no dia seguinte sabendo que "acordou".
- **Resumo invisível**: quando a conversa cresce, as mensagens antigas viram um resumo e a conversa continua na tela inteira, sem "continue em outro chat". Dá pra ler e corrigir o resumo em *Editar contato*.
- **Profundidade** (Groq): Médio, Alto ou Automático. **Segurar o botão de enviar** manda a mensagem caprichada.
- Respostas com parágrafos viram vários balões.
- Limite por minuto ("chiado no sinal"): o app espera e tenta de novo sozinho uma vez.

## Novidades da 1.2
- **Grupos**: no + escolhe "Novo grupo", dá nome, foto, tema e marca as personagens. Cada uma responde com a própria personalidade, memória e motor. Chama alguém pelo nome pra ela responder; senão uma (às vezes duas) responde no sorteio. Cada balão mostra quem falou.
- **Cadência das espontâneas**: no contato, escolhe ~30 min, ~1 h, ~2 h, ~4 h ou ~8 h. É aproximado (30 min vira 25, 40, 32...). Ela pode mandar várias mensagens seguidas, e depois de duas rodadas no vácuo espera tu responder.
- **Assunto das espontâneas**: campo opcional no contato ("manda bom dia", "conta da missão"...).
- **Editar mensagens**: segura qualquer mensagem › Editar.

## Novidades da 1.1
- **Mensagens espontâneas**: a personagem te chama sozinha ao longo do dia (Nunca / Raramente / Às vezes / Grudenta, no contato). Respeita o horário de silêncio dos Ajustes, não manda outra se tu deixou a última no vácuo e chega como notificação. Libera o app em *Ajustes › Liberar bateria* pra Samsung não matar ele em segundo plano.
- **Papel de parede**: um pro app inteiro (Ajustes) e, se quiser, um por conversa (Editar contato).
- **Figurinhas**: botão ☺ na conversa. Cria a partir de qualquer imagem e escreve uma descrição. A personagem não vê a imagem, só lê "~Fulana enviou uma figurinha: ...". Segura uma figurinha no painel pra editar ou apagar.

## Temas
Cyberpunk, Windows 98, Undertale, NieR:Automata, Frutiger Aero, Game Boy Color, Minecraft, Fallout e Alien: Isolation.
Releituras do clima de cada jogo, sem personagens, logos ou marcas.

## Privacidade
As chaves e conversas ficam só no celular. As mensagens são enviadas ao Google (Gemini) ou à Groq para gerar as respostas; no plano grátis do Gemini o Google pode usar esse conteúdo para melhorar os produtos dele.

Fontes: Rajdhani, Share Tech Mono, VT323, Press Start 2P e Pixelify Sans (SIL Open Font License, ver `FONTS_OFL_LICENSE.txt`).
