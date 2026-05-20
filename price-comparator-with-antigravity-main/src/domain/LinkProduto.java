package domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "link_produto")
public class LinkProduto implements EntityInterface {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private UUID id;

    @Column(name = "loja", length = 128, nullable = false)
    private String loja;

    @Column(name = "url", length = 1024, nullable = false)
    private String url;

    @ManyToOne
    @JoinColumn(name = "produto_id")
    private Produto produto;

    public LinkProduto() {
    }

    public LinkProduto(String loja, String url, Produto produto) {
        this.loja = loja;
        this.url = url;
        this.produto = produto;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getLoja() {
        return loja;
    }

    public void setLoja(String loja) {
        this.loja = loja;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public Produto getProduto() {
        return produto;
    }

    public void setProduto(Produto produto) {
        this.produto = produto;
    }

    @Override
    public String toString() {
        return "LinkProduto{" +
                "loja='" + loja + '\'' +
                ", url='" + url + '\'' +
                '}';
    }
}
