package service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import domain.LinkProduto;
import domain.Preco;
import domain.Produto;
import infra.HibernateUtil;
import org.hibernate.Session;
import org.hibernate.Transaction;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Random;

public class CrawlerService {

    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final Random RANDOM = new Random();

    // User-Agents realistas para rotação e evitar bloqueio
    private static final String[] USER_AGENTS = {
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0.0.0 Safari/537.36 Edg/123.0.0.0",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:125.0) Gecko/20100101 Firefox/125.0"
    };

    /**
     * Executa o crawler para todos os produtos cadastrados.
     * Para cada produto, percorre todos os links, busca o preco atual,
     * compara e salva o menor preco no historico.
     */
    public void executarCrawler() {
        List<Produto> produtos = listarProdutosComLinks();

        if (produtos.isEmpty()) {
            System.out.println("Nenhum produto cadastrado. Adicione produtos e links primeiro (opcoes 1 e 5).");
            return;
        }

        System.out.println("=== Iniciando Crawler de Precos ===\n");

        for (Produto produto : produtos) {
            System.out.printf("Produto: %s%n", produto.getNome());

            List<LinkProduto> links = produto.getLinks();
            if (links == null || links.isEmpty()) {
                System.out.println("  -> Nenhum link cadastrado para este produto. Use a opcao 5 para adicionar links.\n");
                continue;
            }

            Float menorPreco = null;
            String lojaMenorPreco = null;

            for (LinkProduto link : links) {
                System.out.printf("  Buscando preco em: %s%n  URL: %s%n", link.getLoja(), link.getUrl());
                try {
                    // Pausa entre requisicoes para nao ser bloqueado (1-3 segundos)
                    Thread.sleep(1000 + RANDOM.nextInt(2000));

                    Float precoEncontrado = buscarPreco(link.getUrl(), link.getLoja());
                    if (precoEncontrado != null) {
                        System.out.printf("  -> Preco encontrado: R$ %.2f%n", precoEncontrado);
                        if (menorPreco == null || precoEncontrado < menorPreco) {
                            menorPreco = precoEncontrado;
                            lojaMenorPreco = link.getLoja();
                        }
                    } else {
                        System.out.println("  -> Nao foi possivel extrair o preco desta pagina.");
                        System.out.println("     (O site pode estar bloqueando ou o produto indisponivel)");
                    }
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                } catch (Exception e) {
                    System.out.printf("  -> Erro ao acessar: %s%n", e.getMessage());
                }
            }

            if (menorPreco != null) {
                System.out.printf("%n  *** Menor preco: R$ %.2f na loja %s ***%n", menorPreco, lojaMenorPreco);
                salvarPrecoHistorico(produto, menorPreco, lojaMenorPreco);
                atualizarPrecoProduto(produto, menorPreco);
            } else {
                System.out.println("  -> Nenhum preco foi encontrado para este produto.");
            }

            System.out.println("---------------------------------\n");
        }

        System.out.println("=== Crawler finalizado ===");
    }

    /**
     * Busca o preco de um produto em uma determinada URL.
     * Estrategia: JSON-LD (mais confiavel) -> seletores CSS especificos -> fallback generico.
     */
    private Float buscarPreco(String url, String loja) throws Exception {
        String userAgent = USER_AGENTS[RANDOM.nextInt(USER_AGENTS.length)];

        Document doc = Jsoup.connect(url)
                .userAgent(userAgent)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8")
                .header("Accept-Language", "pt-BR,pt;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Accept-Encoding", "gzip, deflate, br")
                .header("Cache-Control", "no-cache")
                .header("Pragma", "no-cache")
                .header("Sec-Fetch-Dest", "document")
                .header("Sec-Fetch-Mode", "navigate")
                .header("Sec-Fetch-Site", "none")
                .header("Sec-Fetch-User", "?1")
                .header("Upgrade-Insecure-Requests", "1")
                .referrer("https://www.google.com.br/")
                .timeout(20000)
                .followRedirects(true)
                .ignoreHttpErrors(true)
                .get();

        // 1. Tenta JSON-LD primeiro (mais robusto, nao depende de CSS)
        Float precoJsonLd = extrairPrecoJsonLd(doc);
        if (precoJsonLd != null && precoJsonLd > 0) {
            System.out.println("     (preco obtido via JSON-LD)");
            return precoJsonLd;
        }

        // 2. Tenta seletores especificos da loja
        String lojaLower = loja.toLowerCase().trim();

        if (lojaLower.contains("kabum")) {
            Float preco = extrairPrecoKabum(doc);
            if (preco != null) {
                System.out.println("     (preco obtido via seletor Kabum)");
                return preco;
            }
        } else if (lojaLower.contains("amazon")) {
            Float preco = extrairPrecoAmazon(doc);
            if (preco != null) {
                System.out.println("     (preco obtido via seletor Amazon)");
                return preco;
            }
        } else if (lojaLower.contains("mercado") || lojaLower.contains("mercadolivre")) {
            Float preco = extrairPrecoMercadoLivre(doc);
            if (preco != null) {
                System.out.println("     (preco obtido via seletor MercadoLivre)");
                return preco;
            }
        } else if (lojaLower.contains("magazin") || lojaLower.contains("magalu")) {
            Float preco = extrairPrecoMagalu(doc);
            if (preco != null) {
                System.out.println("     (preco obtido via seletor Magalu)");
                return preco;
            }
        }

        // 3. Fallback generico
        Float precoGenerico = extrairPrecoGenerico(doc);
        if (precoGenerico != null) {
            System.out.println("     (preco obtido via extracao generica)");
        }
        return precoGenerico;
    }

    /**
     * Extrai preco via JSON-LD (schema.org Product/Offer).
     * Este e o metodo mais robusto e funciona para Kabum, Amazon e a maioria das lojas.
     *
     * Exemplo do JSON-LD da Kabum:
     * {
     *   "@type": "Product",
     *   "offers": { "price": 1799.99, "priceCurrency": "BRL" }
     * }
     */
    private Float extrairPrecoJsonLd(Document doc) {
        Elements scripts = doc.select("script[type=application/ld+json]");
        for (Element script : scripts) {
            try {
                String json = script.html().trim();
                if (json.isEmpty()) continue;

                JsonNode root = JSON_MAPPER.readTree(json);

                // Suporta array de objetos JSON-LD e objeto unico
                if (root.isArray()) {
                    for (JsonNode node : root) {
                        Float preco = extrairPrecoDoNode(node);
                        if (preco != null) return preco;
                    }
                } else {
                    Float preco = extrairPrecoDoNode(root);
                    if (preco != null) return preco;
                }
            } catch (Exception e) {
                // JSON invalido ou estrutura inesperada, continua pro proximo script
            }
        }
        return null;
    }

    /**
     * Extrai o preco de um no JSON-LD com tipo Product ou Offer.
     */
    private Float extrairPrecoDoNode(JsonNode node) {
        String type = node.path("@type").asText("");

        // Tipo Product com offers
        if (type.equals("Product") || type.contains("Product")) {
            JsonNode offers = node.path("offers");
            if (!offers.isMissingNode()) {
                // offers pode ser array ou objeto unico
                if (offers.isArray() && offers.size() > 0) {
                    return extrairPrecoDeOffer(offers.get(0));
                } else if (offers.isObject()) {
                    return extrairPrecoDeOffer(offers);
                }
            }
        }

        // Tipo Offer direto
        if (type.equals("Offer") || type.contains("Offer")) {
            return extrairPrecoDeOffer(node);
        }

        return null;
    }

    /**
     * Extrai o valor numerico de preco de um node "Offer" do JSON-LD.
     */
    private Float extrairPrecoDeOffer(JsonNode offer) {
        JsonNode precoNode = offer.path("price");
        if (!precoNode.isMissingNode()) {
            try {
                if (precoNode.isNumber()) {
                    return precoNode.floatValue();
                } else if (precoNode.isTextual()) {
                    String texto = precoNode.asText().trim();
                    return parsePreco(texto);
                }
            } catch (Exception e) {
                // ignora erros de parse
            }
        }
        return null;
    }

    /**
     * Extrai preco da Kabum com seletores CSS atualizados (2025).
     *
     * Seletores identificados por inspecao:
     * - h4.text-4xl: preco principal (PIX/a vista) - formato "R$ 1.799,99"
     * - h4.finalPrice: seletor legado ainda presente em algumas paginas
     * - .finalPrice: variante de classe
     */
    private Float extrairPrecoKabum(Document doc) {
        String[] seletores = {
            // Seletores atuais (2025) - identificados por inspecao ao vivo
            "h4.text-4xl",
            "h4.finalPrice",
            ".finalPrice",
            // Seletores adicionais de fallback
            "[class*='text-4xl']",
            "[class*='finalPrice']",
            "[class*='priceCard']",
            "span.priceCard__Price",
            "[data-testid='price-current']"
        };

        for (String seletor : seletores) {
            Elements elements = doc.select(seletor);
            if (!elements.isEmpty()) {
                String textoPreco = elements.first().text();
                Float preco = parsePreco(textoPreco);
                if (preco != null && preco > 1.0f) {
                    return preco;
                }
            }
        }
        return null;
    }

    /**
     * Extrai preco da Amazon Brasil com seletores atualizados.
     */
    private Float extrairPrecoAmazon(Document doc) {
        String[] seletores = {
            // Preco principal
            "#corePriceDisplay_desktop_feature_div .a-offscreen",
            "#corePrice_feature_div .a-offscreen",
            ".a-price .a-offscreen",
            // Fallbacks
            "span.a-offscreen",
            "#priceblock_ourprice",
            "#priceblock_dealprice",
            "#price_inside_buybox",
            "#newBuyBoxPrice",
            "span.a-price-whole"
        };

        for (String seletor : seletores) {
            Elements elements = doc.select(seletor);
            if (!elements.isEmpty()) {
                String textoPreco = elements.first().text();
                if (textoPreco.isEmpty()) {
                    textoPreco = elements.first().attr("content");
                }
                Float preco = parsePreco(textoPreco);
                if (preco != null && preco > 1.0f) {
                    return preco;
                }
            }
        }
        return null;
    }

    /**
     * Extrai preco do Mercado Livre.
     */
    private Float extrairPrecoMercadoLivre(Document doc) {
        String[] seletores = {
            // Seletores atuais ML
            ".ui-pdp-price__second-line .andes-money-amount__fraction",
            "span.andes-money-amount__fraction",
            ".price-tag-fraction",
            "meta[itemprop=price]"
        };

        for (String seletor : seletores) {
            Elements elements = doc.select(seletor);
            if (!elements.isEmpty()) {
                Element el = elements.first();
                String textoPreco;
                if (el.tagName().equals("meta")) {
                    textoPreco = el.attr("content");
                } else {
                    textoPreco = el.text();
                }
                Float preco = parsePreco(textoPreco);
                if (preco != null && preco > 1.0f) {
                    return preco;
                }
            }
        }
        return null;
    }

    /**
     * Extrai preco do Magazine Luiza (Magalu).
     */
    private Float extrairPrecoMagalu(Document doc) {
        String[] seletores = {
            "p[data-testid='price-value']",
            ".price-template__text",
            "[class*='Price']",
            "meta[itemprop=price]"
        };

        for (String seletor : seletores) {
            Elements elements = doc.select(seletor);
            if (!elements.isEmpty()) {
                Element el = elements.first();
                String textoPreco;
                if (el.tagName().equals("meta")) {
                    textoPreco = el.attr("content");
                } else {
                    textoPreco = el.text();
                }
                Float preco = parsePreco(textoPreco);
                if (preco != null && preco > 1.0f) {
                    return preco;
                }
            }
        }
        return null;
    }

    /**
     * Extracao generica: tenta meta tags e padroes comuns de preco.
     */
    private Float extrairPrecoGenerico(Document doc) {
        // 1. Meta tag itemprop=price (schema.org)
        Elements metaPrice = doc.select("meta[itemprop=price]");
        if (!metaPrice.isEmpty()) {
            Float preco = parsePreco(metaPrice.first().attr("content"));
            if (preco != null && preco > 1.0f) return preco;
        }

        // 2. Meta tag Open Graph price
        Elements ogPrice = doc.select("meta[property=product:price:amount]");
        if (!ogPrice.isEmpty()) {
            Float preco = parsePreco(ogPrice.first().attr("content"));
            if (preco != null && preco > 1.0f) return preco;
        }

        // 3. Elementos com classes/ids tipicos de preco
        String[] padroesCss = {
            "[class*='price']:not([class*='old']):not([class*='original'])",
            "[id*='price']:not([id*='old'])",
            "[itemprop='price']"
        };
        for (String padrao : padroesCss) {
            Elements els = doc.select(padrao);
            for (Element el : els) {
                String texto = el.text();
                if (texto.isEmpty()) texto = el.attr("content");
                Float preco = parsePreco(texto);
                if (preco != null && preco > 10.0f) return preco;
            }
        }

        return null;
    }

    /**
     * Converte texto de preco brasileiro para Float.
     * Exemplos suportados:
     *   "R$ 3.699,00"  -> 3699.0
     *   "3.699,00"     -> 3699.0
     *   "1799.99"      -> 1799.99
     *   "1799,99"      -> 1799.99
     */
    private Float parsePreco(String texto) {
        if (texto == null || texto.trim().isEmpty()) return null;

        try {
            // Remove R$, espacos, nbsp e caracteres nao numericos (exceto ponto e virgula)
            String limpo = texto
                .replaceAll("\u00a0", " ")  // non-breaking space
                .replaceAll("[^0-9.,]", "")
                .trim();

            if (limpo.isEmpty()) return null;

            // Formato brasileiro com virgula decimal: 3.699,00
            if (limpo.contains(",")) {
                if (limpo.contains(".")) {
                    // Tem ponto de milhar E virgula decimal: 3.699,00
                    limpo = limpo.replace(".", "").replace(",", ".");
                } else {
                    // Apenas virgula: pode ser decimal brasileiro (1799,99)
                    limpo = limpo.replace(",", ".");
                }
            }
            // Se so tem ponto, ja esta no formato americano (1799.99)

            float valor = Float.parseFloat(limpo);

            // Sanidade: preco deve ser entre R$1 e R$1.000.000
            if (valor < 1.0f || valor > 1_000_000.0f) return null;

            return valor;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Salva o menor preco encontrado no historico do produto.
     */
    private void salvarPrecoHistorico(Produto produto, Float menorPreco, String loja) {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            Transaction tx = session.beginTransaction();
            Produto managed = session.get(Produto.class, produto.getId());
            if (managed != null) {
                Preco preco = new Preco(new Date(), menorPreco, loja, managed);
                session.persist(preco);
                tx.commit();
                System.out.printf("  [OK] Preco salvo no historico: R$ %.2f (%s)%n", menorPreco, loja);
            } else {
                tx.rollback();
                System.out.println("  [ERRO] Produto nao encontrado no banco para salvar historico.");
            }
        }
    }

    /**
     * Atualiza o preco atual do produto com o menor preco encontrado.
     */
    private void atualizarPrecoProduto(Produto produto, Float menorPreco) {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            Transaction tx = session.beginTransaction();
            Produto managed = session.get(Produto.class, produto.getId());
            if (managed != null) {
                managed.setPreco(menorPreco);
                tx.commit();
            } else {
                tx.rollback();
            }
        }
    }

    /**
     * Lista todos os produtos com seus links carregados (eager fetch).
     */
    private List<Produto> listarProdutosComLinks() {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            return session.createQuery(
                            "SELECT DISTINCT p FROM Produto p LEFT JOIN FETCH p.links ORDER BY p.nome",
                            Produto.class)
                    .getResultList();
        }
    }

    /**
     * Exibe o historico completo de precos de um produto com tabela formatada.
     */
    public void exibirHistorico(Produto produto) {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            List<Preco> historico = session.createQuery(
                            "FROM Preco p WHERE p.produto.id = :produtoId ORDER BY p.dataAtual DESC",
                            Preco.class)
                    .setParameter("produtoId", produto.getId())
                    .getResultList();

            System.out.printf("%n========== HISTORICO DE PRECOS ==========%n");
            System.out.printf("Produto: %s%n", produto.getNome());
            System.out.println("==========================================");

            if (historico.isEmpty()) {
                System.out.println("Nenhum historico de precos registrado.");
                System.out.println("Execute o crawler (opcao 8) para registrar precos.");
                System.out.println("==========================================");
                return;
            }

            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss");
            String linha = "+----------------------+---------------+------------------+";

            System.out.println(linha);
            System.out.printf("| %-20s | %-13s | %-16s |%n", "Data/Hora", "Preco", "Loja");
            System.out.println(linha);

            Float menorPrecoHistorico = null;
            String lojaDoMenor = null;
            Date dataDoMenor = null;

            for (Preco p : historico) {
                String dataFormatada = sdf.format(p.getDataAtual());
                String lojaFormatada = p.getLoja() != null ? p.getLoja() : "N/A";
                System.out.printf("| %-20s | R$ %,-10.2f | %-16s |%n",
                        dataFormatada,
                        p.getPreco(),
                        lojaFormatada.length() > 16 ? lojaFormatada.substring(0, 16) : lojaFormatada);

                // Calcula menor preco de toda a historia
                if (menorPrecoHistorico == null || p.getPreco() < menorPrecoHistorico) {
                    menorPrecoHistorico = p.getPreco();
                    lojaDoMenor = lojaFormatada;
                    dataDoMenor = p.getDataAtual();
                }
            }

            System.out.println(linha);
            System.out.printf("Total de registros: %d%n", historico.size());
            System.out.println();

            // Resumo estatistico
            Preco maisRecente = historico.get(0);
            System.out.println("--- Resumo ---");
            System.out.printf("Preco mais recente : R$ %.2f (%s) em %s%n",
                    maisRecente.getPreco(),
                    maisRecente.getLoja() != null ? maisRecente.getLoja() : "N/A",
                    sdf.format(maisRecente.getDataAtual()));
            if (menorPrecoHistorico != null) {
                System.out.printf("Menor preco ja visto: R$ %.2f (%s) em %s%n",
                        menorPrecoHistorico,
                        lojaDoMenor,
                        sdf.format(dataDoMenor));
            }
            System.out.println("==========================================");
        }
    }
}
