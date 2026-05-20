import domain.LinkProduto;
import domain.Produto;
import infra.HibernateUtil;
import service.CrawlerService;
import service.ProdutoService;
import service.ServiceInterface;

import java.util.List;

void main() {
    ProdutoService service = new ProdutoService();
    CrawlerService crawlerService = new CrawlerService();

    try {
        boolean menuAtivo = true;
        while (menuAtivo) {
            int opcaoSelecionada = menu();
            switch (opcaoSelecionada) {
                case 1:
                    adicionarProduto(service);
                    break;
                case 2:
                    listarProdutos(service);
                    break;
                case 3:
                    editarProdutos(service);
                    break;
                case 4:
                    deletarProdutos(service);
                    break;
                case 5:
                    adicionarLink(service);
                    break;
                case 6:
                    listarLinks(service);
                    break;
                case 7:
                    removerLink(service);
                    break;
                case 8:
                    executarCrawler(crawlerService);
                    break;
                case 9:
                    verHistorico(service, crawlerService);
                    break;
                case 0:
                    menuAtivo = false;
                    break;
            }
        }
    } finally {
        HibernateUtil.shutdown();
    }
}

public void adicionarProduto(ServiceInterface service) {
    String sku = IO.readln("Digite a SKU do produto: ");
    String nome = IO.readln("Digite o nome do produto: ");
    String marca = IO.readln("Digite a marca do produto: ");
    String descricao = IO.readln("Digite a descricao do produto: ");
    Float preco = Float.parseFloat(IO.readln("Digite o preco do produto: "));

    Produto produto = new Produto(sku, nome, marca, descricao, preco);

    service.add(produto);
}

public void listarProdutos(ServiceInterface service) {
    service.list();
}

public void editarProdutos(ServiceInterface service) {
    System.out.println("Atualmente temos os seguintes produtos cadastrados: ");
    service.list();
    int indice = Integer.parseInt(IO.readln("Digite o indice do produto que deseja editar: "));

    Produto produto = (Produto) service.findByIndex(indice);
    produto.setSku(IO.readln("Informe o novo SKU do produto: "));
    produto.setNome(IO.readln("Informe o novo nome do produto: "));
    produto.setDescricao(IO.readln("Informe a nova descricao do produto: "));
    produto.setMarca(IO.readln("Informe a nova marca do produto: "));
    produto.setPreco(Float.parseFloat(IO.readln("Informe o novo preco do produto: ")));

    service.edit(produto, produto.getId());
}

public void deletarProdutos(ServiceInterface service) {
    System.out.println("Atualmente temos os seguintes produtos cadastrados: ");
    service.list();
    int indice = Integer.parseInt(IO.readln("Digite o indice do produto que deseja deletar: "));
    Produto produto = (Produto) service.findByIndex(indice);
    service.remove(produto);
}

public void adicionarLink(ServiceInterface service) {
    System.out.println("Selecione o produto para adicionar links:");
    service.list();
    int indice = Integer.parseInt(IO.readln("Digite o indice do produto: "));
    Produto produto = (Produto) service.findByIndex(indice);

    String loja = IO.readln("Digite o nome da loja (ex: Amazon, Kabum): ");
    String url = IO.readln("Digite a URL do produto nessa loja: ");

    LinkProduto link = new LinkProduto(loja, url, produto);

    ((ProdutoService) service).adicionarLink(produto, link);
    System.out.printf("Link da loja '%s' adicionado ao produto '%s'.%n", loja, produto.getNome());
}

public void listarLinks(ServiceInterface service) {
    System.out.println("Selecione o produto para ver seus links:");
    service.list();
    int indice = Integer.parseInt(IO.readln("Digite o indice do produto: "));
    Produto produto = (Produto) service.findByIndex(indice);

    List<LinkProduto> links = ((ProdutoService) service).listarLinks(produto);

    if (links.isEmpty()) {
        System.out.println("Nenhum link cadastrado para este produto.");
        return;
    }

    System.out.printf("%nLinks do produto '%s':%n", produto.getNome());
    System.out.println("---------------------------------");
    for (int i = 0; i < links.size(); i++) {
        LinkProduto link = links.get(i);
        System.out.printf("Indice: %d%n", i);
        System.out.printf("Loja: %s%n", link.getLoja());
        System.out.printf("URL: %s%n", link.getUrl());
        System.out.println("---------------------------------");
    }
}

public void removerLink(ServiceInterface service) {
    System.out.println("Selecione o produto:");
    service.list();
    int indiceProduto = Integer.parseInt(IO.readln("Digite o indice do produto: "));
    Produto produto = (Produto) service.findByIndex(indiceProduto);

    List<LinkProduto> links = ((ProdutoService) service).listarLinks(produto);

    if (links.isEmpty()) {
        System.out.println("Nenhum link cadastrado para este produto.");
        return;
    }

    System.out.printf("%nLinks do produto '%s':%n", produto.getNome());
    for (int i = 0; i < links.size(); i++) {
        System.out.printf("%d - %s (%s)%n", i, links.get(i).getLoja(), links.get(i).getUrl());
    }

    int indiceLink = Integer.parseInt(IO.readln("Digite o indice do link que deseja remover: "));
    LinkProduto link = links.get(indiceLink);
    ((ProdutoService) service).removerLink(produto, link);
    System.out.printf("Link da loja '%s' removido.%n", link.getLoja());
}

public void executarCrawler(CrawlerService crawlerService) {
    System.out.println("\nIniciando o crawler...\n");
    crawlerService.executarCrawler();
}

public void verHistorico(ServiceInterface service, CrawlerService crawlerService) {
    System.out.println("Selecione o produto para ver o historico de precos:");
    service.list();
    int indice = Integer.parseInt(IO.readln("Digite o indice do produto: "));
    Produto produto = (Produto) service.findByIndex(indice);

    crawlerService.exibirHistorico(produto);
}

public Integer menu() {
    System.out.println("\n========== MENU ==========");
    System.out.println("1 = Adicionar um novo produto");
    System.out.println("2 = Listar os produtos");
    System.out.println("3 = Editar um produto");
    System.out.println("4 = Deletar um produto");
    System.out.println("--- Links de Lojas ---");
    System.out.println("5 = Adicionar link de loja a um produto");
    System.out.println("6 = Listar links de um produto");
    System.out.println("7 = Remover link de um produto");
    System.out.println("--- Crawler ---");
    System.out.println("8 = Executar crawler de precos");
    System.out.println("9 = Ver historico de precos");
    System.out.println("0 = Sair");
    System.out.println("==========================");
    System.out.print("Opcao: ");

    int opcao = Integer.parseInt(IO.readln());
    return opcao;
}
