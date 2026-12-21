package br.com.leaosomogyi.lkd.validacaoerros.repository;

import java.util.List;
import java.util.Optional;

import br.com.leaosomogyi.lkd.validacaoerros.domain.DuplicateSkuException;
import br.com.leaosomogyi.lkd.validacaoerros.domain.Product;

/**
 * Repository do catálogo como <b>interface do domínio</b> (mesmas operações do {@code IProductRepository}
 * do repo .NET). Id que não é ObjectId é tratado como inexistente (vazio / {@code false}), sem exceção.
 */
public interface ProductRepository {

    /** Até {@code limit} produtos, em ordem de {@code _id} crescente. */
    List<Product> findAll(int limit);

    Optional<Product> findById(String id);

    /** @throws DuplicateSkuException se o SKU já existe */
    Product insert(Product product);

    /**
     * @return {@code false} se o produto não existe
     * @throws DuplicateSkuException se o SKU já é de OUTRO produto
     */
    boolean update(Product product);

    /** @return {@code false} se o produto não existe. */
    boolean deleteById(String id);
}
