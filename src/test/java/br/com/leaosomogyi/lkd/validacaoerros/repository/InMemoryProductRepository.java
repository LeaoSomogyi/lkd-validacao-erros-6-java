package br.com.leaosomogyi.lkd.validacaoerros.repository;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;

import org.bson.types.ObjectId;

import br.com.leaosomogyi.lkd.validacaoerros.domain.DuplicateSkuException;
import br.com.leaosomogyi.lkd.validacaoerros.domain.Product;

/**
 * Fake em memória que substitui o {@code mongoProductRepository} nos testes {@code @SpringBootTest}, com a regra do índice
 * {@code sku_unique}. Ordenado por id (ObjectId em hex cresce com o tempo, como o {@code _id} do Mongo).
 * <p>
 * Guarda e devolve CÓPIAS, como um banco faria. Sem isso, o service alteraria o objeto guardado antes do {@code update}, e
 * um PUT recusado com 409 pareceria ter sido gravado.
 */
public class InMemoryProductRepository implements ProductRepository {

    private final ConcurrentSkipListMap<String, Product> store = new ConcurrentSkipListMap<>();

    @Override
    public List<Product> findAll(int limit) {
        return store.values().stream().limit(limit).map(InMemoryProductRepository::copy).toList();
    }

    @Override
    public Optional<Product> findById(String id) {
        if (id == null || !ObjectId.isValid(id)) {
            return Optional.empty();
        }
        return Optional.ofNullable(store.get(id)).map(InMemoryProductRepository::copy);
    }

    @Override
    public synchronized Product insert(Product product) {
        checkSku(product);
        product.setId(new ObjectId().toHexString());
        store.put(product.getId(), copy(product));
        return product;
    }

    @Override
    public synchronized boolean update(Product product) {
        if (product.getId() == null || !store.containsKey(product.getId())) {
            return false;
        }
        checkSku(product);
        store.put(product.getId(), copy(product));
        return true;
    }

    @Override
    public boolean deleteById(String id) {
        return id != null && store.remove(id) != null;
    }

    /** Limpa entre os testes (o contexto, e portanto o fake, é compartilhado). */
    public void clear() {
        store.clear();
    }

    private void checkSku(Product product) {
        boolean taken = store.values().stream()
                .anyMatch(other -> other.getSku().equals(product.getSku()) && !other.getId().equals(product.getId()));
        if (taken) {
            throw new DuplicateSkuException(product.getSku());
        }
    }

    private static Product copy(Product source) {
        Product copy = new Product(source.getName(), source.getSku(), source.getPrice(), source.getStock(),
                source.getCreatedAt());
        copy.setId(source.getId());
        return copy;
    }
}
