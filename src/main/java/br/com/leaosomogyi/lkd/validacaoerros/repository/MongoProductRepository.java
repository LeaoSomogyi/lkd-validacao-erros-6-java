package br.com.leaosomogyi.lkd.validacaoerros.repository;

import java.util.List;
import java.util.Optional;

import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import br.com.leaosomogyi.lkd.validacaoerros.domain.DuplicateSkuException;
import br.com.leaosomogyi.lkd.validacaoerros.domain.Product;

/**
 * O repository "de verdade", com {@link MongoTemplate}, e o ÚNICO lugar do projeto que traduz exceção: a de infraestrutura
 * ("o índice recusou") vira a de domínio ("o SKU já existe").
 * <p>
 * Metade da tradução vem pronta: o Spring Data converte o {@code MongoWriteException} do driver em
 * {@link DuplicateKeyException}, a mesma exceção de qualquer banco suportado pelo Spring. No .NET a checagem é no erro do
 * driver ({@code ex.WriteError.Category == ServerErrorCategory.DuplicateKey}).
 * <p>
 * Por que não consultar antes ({@code existsBySku})? Corrida: duas requisições simultâneas passam pela consulta e as duas
 * gravam. O índice único é a única checagem que o banco faz junto com a escrita.
 * <p>
 * Nome explícito ({@code "mongoProductRepository"}): é por ele que os testes trocam este bean por um fake
 * em memória ({@code @TestBean}).
 */
@Repository("mongoProductRepository")
public class MongoProductRepository implements ProductRepository {

    private static final Sort BY_ID = Sort.by(Sort.Direction.ASC, "_id");

    private final MongoTemplate mongoTemplate;

    public MongoProductRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public List<Product> findAll(int limit) {
        return mongoTemplate.find(new Query().with(BY_ID).limit(limit), Product.class);
    }

    @Override
    public Optional<Product> findById(String id) {
        if (!isValid(id)) {
            return Optional.empty();
        }
        return Optional.ofNullable(mongoTemplate.findById(id, Product.class));
    }

    @Override
    public Product insert(Product product) {
        try {
            return mongoTemplate.insert(product);
        } catch (DuplicateKeyException ex) {
            throw new DuplicateSkuException(product.getSku());
        }
    }

    @Override
    public boolean update(Product product) {
        if (!isValid(product.getId()) || !mongoTemplate.exists(byId(product.getId()), Product.class)) {
            return false;
        }
        try {
            mongoTemplate.save(product);
        } catch (DuplicateKeyException ex) {
            // Manter o próprio SKU não cai aqui: para o índice, é o mesmo documento.
            throw new DuplicateSkuException(product.getSku());
        }
        return true;
    }

    @Override
    public boolean deleteById(String id) {
        if (!isValid(id)) {
            return false;
        }
        return mongoTemplate.remove(byId(id), Product.class).getDeletedCount() > 0;
    }

    private static boolean isValid(String id) {
        return id != null && ObjectId.isValid(id);
    }

    /** O mapeador converte o String (24 hex) para ObjectId porque o campo é o {@code @Id}. */
    private static Query byId(String id) {
        return new Query(Criteria.where("id").is(id));
    }
}
