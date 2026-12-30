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

## Novidades da 1.6.1
- **Bloqueio**: depois de uns 3 dias de vácuo (com pelo menos 3 rodadas de mensagens dela sem resposta), ela te bloqueia: não dá pra mandar nada e aparece "🚫 te bloqueou". Ela desbloqueia sozinha depois de uns 2 dias e, quando tu falar com ela, reage ao que aconteceu.

## Novidades da 1.6
- **Humor ⚠️**: no topo da conversa, o ícone abre o estado da personagem: Stress, Sofrimento, Saudade, Felicidade, Sanidade e Afinidade. É calculado pelo app a partir do histórico (vácuos, respostas rápidas, dias de conversa). O ícone fica aceso quando algo preocupa. Nos Ajustes dá pra escolher se o humor só aparece ou se também influencia o jeito dela falar.

## Novidades da 1.5
- **Memória compartilhada**: no privado, a personagem lembra do que rolou nos grupos dela (resumo + últimas falas). No grupo, ela lembra da conversa particular contigo, mas trata como segredo dela: as outras não sabem, e ela só conta se fizer sentido.

## Novidades da 1.4
- **Temas fofinhos**: Gamer Girl ♡ (rosa e lilás com corações e brilhos, sinal em coraçõezinhos), Sakura 🌸 (pétalas caindo), Mensageiro 2005 (vibe messenger antigo, "Fulana diz:") e Aero Extremo ✦ (céu, mar, bolhas e balões de vidro brilhante).
- **Chamar atenção 📳**: no ⋮ da conversa. A tela treme e a personagem reage.

## Novidades da 1.3
- **Roleplay texting**: *texto entre asteriscos* é ação. Elas entendem e usam, e o app mostra em itálico.
- **Rajadas**: às vezes elas mandam 2 a 4 mensagens seguidas, aparecendo uma por uma como gente digitando.
- **Vácuo dá ruim**: depois de 2 rodadas sem resposta ela fica impaciente, depois brava, depois dramática ("😠 brava contigo" no topo). Quando tu responde, ela cobra. Depois de 6 rodadas, desiste e espera.
- **Cadência a partir de ~5 min** (5, 10, 15, 20, 30, 45 min, 1 h, 2 h, 4 h, 8 h).
- **6 temas novos**: Synthwave, Vaporwave, Caderno, Gótico, Rebelde e Lo-fi (15 no total).
- **Ouvir**: segura uma mensagem › Ouvir, com a voz do celular (não gasta cota).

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
Cyberpunk, Windows 98, Undertale, NieR:Automata, Frutiger Aero, Game Boy Color, Minecraft, Fallout, Alien: Isolation, Synthwave, Vaporwave, Caderno, Gótico, Rebelde, Lo-fi, Gamer Girl, Sakura, Mensageiro 2005 e Aero Extremo.
Releituras do clima de cada jogo, sem personagens, logos ou marcas.

## Privacidade
As chaves e conversas ficam só no celular. As mensagens são enviadas ao Google (Gemini) ou à Groq para gerar as respostas; no plano grátis do Gemini o Google pode usar esse conteúdo para melhorar os produtos dele.

Fontes: Rajdhani, Share Tech Mono, VT323, Press Start 2P, Pixelify Sans, Caveat, Cinzel, Bangers e Orbitron (SIL Open Font License, ver `FONTS_OFL_LICENSE.txt`).
