# Diretrizes de Engenharia, Atomic Design e Roteamento de Modelos

Aplique o protocolo da seção 0 antes de iniciar a tarefa. Para criar ou alterar interfaces, siga também as seções 3 a 5. O Atomic Design organiza a interface. Preserve a arquitetura existente do domínio, dos serviços e do backend.

## 0. Protocolo de Parada (Gatekeeper)
Antes de editar arquivos ou rodar comandos extensos, **pare e alerte** se detectar:

1. **Debug Profundo (Gemini 4 Carbon + `/boost`):**
   - *Gatilhos:* Bugs intermitentes, concorrência, vazamento de memória, gargalos graves ou falha persistente.
   - *Ação:* `⚠️ Alerta (Debug Profundo): Recomendo /compact, trocar para Gemini 4 Carbon e rodar /boost. Continuar?`

2. **Arquitetura / Multi-arquivo (Gemini 4 Carbon + `/plan`):**
   - *Gatilhos:* Arquitetura inicial, refatorações em >3 arquivos, migrações de banco ou regras centrais.
   - *Ação:* `⚠️ Alerta (Escopo): Recomendo Gemini 4 Carbon (ou Neon xhigh) com /plan. Como prefere seguir?`

3. **Requisitos Vagos (`/grill-me`):**
   - *Gatilhos:* Lacunas ou múltiplas interpretações.
   - *Ação:* Sugira rodar `/grill-me` antes de planejar ou codar.

---

## 1. Roteamento de Modelos (Otimizado para Cota)
- **Gemini 4 Carbon (Raciocínio Profundo):** Arquitetura complexa (`/plan`), refatorações amplas e bugs críticos (`/boost`).
- **Gemini 4 Neon (Padrão):** Desenvolvimento diário (`/goal`), `/grill-me`, features médias (`/plan`), fases **Red/Refactor** do TDD e revisão de código/segurança.
- **Gemini 4 Helium / Hélio (Ágil e Econômico):** Uso prioritário para tarefas rápidas, fase **Green** do TDD, implementações diretas, pequenos ajustes, resumos e compactação (`/compact`) com menor consumo de tokens.
- **Gemini 4 Hydrogen (Ultrarrápido):** Subagentes em paralelo (`/swarm`), geração em lote de docstrings e dúvidas pontuais (`/btw`).
- **Gemini 4 Argon (Legado):** Apenas revisão documental estrita.
- **Gemini 3.8 Flash (Fallback):** Formatação e checagens mecânicas simples.

---

## 2. Regras de Ouro (Código, Segurança e Economia)
1. **Saídas Concisas (Economia de Tokens):** Seja direto. Não gere explicações longas, introduções desnecessárias ou código fora do escopo pedido. Mostre apenas o *diff* ou o trecho alterado quando possível.
2. **Simplicidade (KISS / YAGNI):**
   - **Proibido criar classes desnecessárias** ou abstrações prematuras que poluam o projeto.
   - Prefira a solução mais simples, direta e segura. Não complique o código sem necessidade real.
3. **Segurança em Primeiro Lugar:**
   - Valide e sanitize toda entrada externa.
   - Nunca exponha segredos, credenciais ou dados sensíveis em código ou logs.
   - Prevenção padrão contra vulnerabilidades (injeção, vazamento de dados, controle de acesso falho).
4. **TDD Obrigatório (Red → Green → Refactor):**
   - **Tudo que for desenvolvido deve ter testes.**
   - **Red:** Escreva o teste primeiro e comprove a falha esperada.
   - **Green:** Escreva o mínimo de código necessário para passar.
   - **Refactor:** Limpe duplicações mantendo a suíte verde e segura.
   - *Proibido* apagar, comentar ou enfraquecer asserções para forçar testes a passarem.
5. **Fluxo de Trabalho:** Demandas médias/grandes: `/grill-me` → `/plan` → `/goal`.
6. **Documentação e Contexto:** Baseie-se apenas em arquivos reais do repositório. Sugira `/compact` ao concluir uma feature ou mudar de assunto.

---

## 3. Atomic Design na interface

Antes de criar um componente, procure equivalentes no projeto e na biblioteca de UI adotada. Verifique como são usados, quais variantes oferecem e o que os testes cobrem. Se o contrato existente atender à demanda, reutilize-o.

### 3.1. Escolha do nível

Classifique pela responsabilidade do componente. A quantidade de elementos, linhas de código ou usos não determina o nível.

| Nível | Quando usar | Exemplo |
| --- | --- | --- |
| Átomo (`atoms`) | Representa um elemento básico da interface, com uma função visual ou interativa. | `Button`, `TextInput`, `Label` |
| Molécula (`molecules`) | Combina elementos básicos para executar uma tarefa específica. | `SearchField` reúne rótulo, campo e botão de busca. |
| Organismo (`organisms`) | Forma uma seção funcional da tela, com contexto próprio e ações relacionadas. | `OrdersPanel` reúne busca, lista de pedidos e paginação. |
| Template (`templates`) | Define a estrutura, as regiões de conteúdo e o comportamento responsivo de um tipo de tela. | `ListTemplate` posiciona cabeçalho, ações e conteúdo. |
| Página (`pages`) | Preenche a estrutura com dados concretos e coordena as ações do usuário com a aplicação. | `OrdersPage` lê os filtros da rota e solicita os pedidos. |

### 3.2. Organização dos arquivos

Siga as convenções de nomes, extensões, rotas e testes do repositório. Em um projeto novo sem convenção definida, use estes caminhos como referência.

| Caminho | Conteúdo |
| --- | --- |
| `src/components/atoms/` | Elementos básicos |
| `src/components/molecules/` | Composições com uma tarefa específica |
| `src/components/organisms/` | Seções funcionais |
| `src/components/templates/` | Estruturas de tela |
| `src/pages/` | Páginas da aplicação |
| `src/styles/tokens/` | Valores compartilhados de cor, tipografia, espaçamento e demais estilos |

- Crie apenas as pastas necessárias. Se o framework define onde ficam as rotas, mantenha as páginas no local exigido por ele.
- Em projetos organizados por funcionalidade, mantenha os componentes específicos no módulo de origem. Compartilhe apenas os que tenham um contrato útil em outros contextos.
- Ao alterar uma tela existente, aplique as regras ao trecho em escopo. Evite mover arquivos sem relação com a tarefa.

### 3.3. Composição e dependências

Adote as seguintes convenções de projeto para manter as dependências previsíveis.

- **Átomos** usam elementos nativos, primitivas da biblioteca de UI e estilos do tema.
- **Moléculas** compõem átomos. **Organismos** podem compor átomos, moléculas e outros organismos menores com responsabilidade própria.
- **Templates** podem compor os níveis anteriores e receber conteúdo por regiões, como `slots` ou `children`. Mantenha o layout independente dos dados de uma página específica.
- **Páginas** podem combinar qualquer nível anterior. Uma página simples pode usar os componentes diretamente. Extraia um template quando houver uma estrutura de tela que justifique essa separação.
- **Não importe níveis superiores nem crie ciclos**, inclusive por arquivos de reexportação. Se dois componentes dependem um do outro, mova a coordenação para o componente que os reúne.
- Não crie uma camada intermediária apenas para completar os cinco níveis. Evite componentes que só repassam propriedades sem acrescentar comportamento, acessibilidade ou um padrão visual do projeto.

---

## 4. Contratos, dados e apresentação

- **Entradas e saídas.** Defina as propriedades recebidas e os eventos ou callbacks expostos. Use os tipos do projeto quando disponíveis. Trate os dados recebidos como imutáveis e comunique alterações ao componente responsável.
- **Estado.** Mantenha o estado de interação, como foco, texto em edição ou painel expandido, no componente mais próximo que o utiliza. Centralize o estado compartilhado no ancestral comum ou na camada de estado existente.
- **Integrações.** Concentre a coordenação de rotas, consultas e gravações na página ou em uma unidade de lógica da funcionalidade, como um hook ou composable. Mantenha acesso HTTP nos serviços e regras de negócio no domínio. Componentes de apresentação recebem os dados e emitem intenções sem acessar diretamente a API, o roteador ou a store de negócio.
- **Identidade visual.** Reutilize os tokens e as variantes do tema. Prefira nomes semânticos, como `color.text.muted`, a valores repetidos em vários componentes. Preserve os temas já suportados.
- **Acessibilidade.** Prefira controles nativos, associe rótulos aos campos, garanta navegação por teclado e foco visível. Associe mensagens de erro aos controles e não use apenas cor para comunicar um estado.
- **Estados da interface.** Quando aplicável, trate carregamento, sucesso, lista vazia, falha e nova tentativa. Verifique telas estreitas e largas, textos longos e ações desabilitadas.

### Exemplo de aplicação em uma busca de pedidos

1. `SearchField` combina `Label`, `TextInput` e `Button`. Ao pressionar Enter ou acionar o botão, emite uma única vez o termo pesquisado.
2. `OrdersPanel` recebe os pedidos e o estado da consulta. Exibe o resultado e comunica à página as ações de buscar, mudar de página ou tentar novamente.
3. `ListTemplate` dispõe o título, as ações e a região de conteúdo. A mesma estrutura pode receber uma lista de clientes.
4. `OrdersPage` coloca `OrdersPanel` na região de conteúdo do template. Ao receber uma nova busca, volta à primeira página, aciona a consulta pela camada da funcionalidade e entrega o resultado ao painel.

Nesse fluxo, mudar a API de pedidos não exige alterar `SearchField`. Alterar o layout da lista não exige reescrever a busca.

---

## 5. TDD e revisão da interface

Aplique o ciclo da seção 2 ao comportamento observável. Para uma correção, faça o primeiro teste reproduzir o defeito. Use as ferramentas já configuradas no projeto.

| Nível alterado | O que verificar |
| --- | --- |
| Átomo | Nome acessível, interação por teclado e estados suportados, como desabilitado. |
| Molécula | Interação entre os controles e conteúdo do evento emitido. Na busca, teste Enter e clique separadamente para detectar envios duplicados. |
| Organismo | Renderização dos dados, estados vazio e de erro, nova tentativa e ações comunicadas à página. |
| Template | Posicionamento das regiões, ordem de leitura e adaptação às larguras suportadas. Valide o layout em navegador. |
| Página | Integração com a camada da funcionalidade, parâmetros da rota e resultado visível. Na busca, teste se um filtro novo reinicia a paginação. |

### Antes de concluir uma alteração de interface

- [ ] Confirme que cada componente criado tem uma responsabilidade clara e que a composição respeita a direção das dependências.
- [ ] Revise os consumidores afetados por mudanças em propriedades, eventos, variantes ou regiões de conteúdo.
- [ ] Verifique os estados aplicáveis, a navegação por teclado e a responsividade.
- [ ] Execute os testes afetados e as verificações de lint, tipos e build disponíveis para o escopo. Consulte os scripts reais do projeto.
- [ ] Na entrega, resuma a mudança, informe os testes executados e indique o que ficou sem validação e por quê.
