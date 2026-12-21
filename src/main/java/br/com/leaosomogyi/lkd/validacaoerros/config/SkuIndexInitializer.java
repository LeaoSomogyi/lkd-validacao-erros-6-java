package br.com.leaosomogyi.lkd.validacaoerros.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.stereotype.Component;

import br.com.leaosomogyi.lkd.validacaoerros.domain.Product;

/**
 * Cria o índice único {@code sku_unique} no startup: é ele, e não uma consulta prévia, que garante o 409.
 * <p>
 * Os apps Java e .NET podem apontar para o mesmo banco, então nome, chave e opções são IDÊNTICOS nos dois: criar de
 * novo um índice igual não faz nada; com definição diferente, o Mongo recusa e o app que subiu por último cai.
 * <p>
 * Não usamos {@code @Indexed} + {@code spring.data.mongodb.auto-index-creation} de propósito: índice declarado na
 * entidade é assunto do post #7. Equivalente .NET: {@code IHostedService} com {@code Indexes.CreateOneAsync}.
 */
@Component
public class SkuIndexInitializer implements ApplicationRunner {

    public static final String INDEX_NAME = "sku_unique";

    private static final Logger log = LoggerFactory.getLogger(SkuIndexInitializer.class);

    private final MongoOperations mongo;

    public SkuIndexInitializer(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            mongo.indexOps(Product.class)
                    .createIndex(new Index().on("sku", Sort.Direction.ASC).unique().named(INDEX_NAME));
            log.info("Índice {} pronto em products.sku", INDEX_NAME);
        } catch (RuntimeException ex) {
            if (!isDuplicateData(ex)) {
                throw ex;
            }
            // Volume antigo (ex.: os smokes dos posts 1 a 5 gravaram o mesmo SKU várias vezes): o app continua útil.
            log.warn("O índice {} NÃO foi criado: a coleção products já tem SKUs repetidos. O app sobe mesmo assim, mas "
                    + "SKU duplicado não vai virar 409. Para resolver, apague o volume: docker compose down -v. Causa: {}",
                    INDEX_NAME, ex.getMessage());
        }
    }

    /**
     * "Os DADOS já estão duplicados?" (código 11000 do Mongo). O Spring Data já traduz o erro do driver.
     * <p>
     * Cuidado com o tipo: conflito de DEFINIÇÃO de índice (códigos 85 e 86) vira {@code DataIntegrityViolationException},
     * que é a classe MÃE de {@link DuplicateKeyException}. Testar pela mãe esconderia um erro de configuração.
     */
    static boolean isDuplicateData(Throwable ex) {
        return ex instanceof DuplicateKeyException;
    }
}
