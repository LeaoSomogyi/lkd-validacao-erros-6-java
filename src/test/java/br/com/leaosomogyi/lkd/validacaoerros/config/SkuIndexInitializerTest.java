package br.com.leaosomogyi.lkd.validacaoerros.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.bson.BsonDocument;
import org.bson.BsonInt32;
import org.bson.BsonString;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.mongodb.core.MongoExceptionTranslator;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.IndexDefinition;
import org.springframework.data.mongodb.core.index.IndexOperations;

import com.mongodb.MongoCommandException;
import com.mongodb.ServerAddress;

import br.com.leaosomogyi.lkd.validacaoerros.domain.Product;

/**
 * O classificador "é duplicidade?" recebe erros do DRIVER passados pela tradução real do Spring Data, para o teste não
 * depender só da nossa leitura de qual exceção sai de lá.
 */
class SkuIndexInitializerTest {

    private final MongoOperations mongo = mock(MongoOperations.class);
    private final IndexOperations indexOperations = mock(IndexOperations.class);
    private final SkuIndexInitializer initializer = new SkuIndexInitializer(mongo);

    @BeforeEach
    void setUp() {
        when(mongo.indexOps(Product.class)).thenReturn(indexOperations);
    }

    @Test
    void createsTheIndexWithTheSharedDefinition() {
        initializer.run(null);

        ArgumentCaptor<IndexDefinition> index = ArgumentCaptor.forClass(IndexDefinition.class);
        verify(indexOperations).createIndex(index.capture());
        assertThat(index.getValue().getIndexKeys()).isEqualTo(new Document("sku", 1));
        assertThat(index.getValue().getIndexOptions()).isEqualTo(new Document("name", "sku_unique").append("unique", true));
    }

    @Test
    void repeatedSkusAreOnlyAWarning() {
        when(indexOperations.createIndex(any())).thenThrow(translated(11000, "E11000 duplicate key error collection"));

        assertThatCode(() -> initializer.run(null)).doesNotThrowAnyException();
    }

    @Test
    void anyOtherErrorStopsTheStartup() {
        when(indexOperations.createIndex(any())).thenThrow(new DataAccessResourceFailureException("sem conexão"));

        assertThatThrownBy(() -> initializer.run(null)).isInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test
    void onlyDuplicateDataCountsAsDuplicate() {
        assertThat(SkuIndexInitializer.isDuplicateData(translated(11000, "E11000 duplicate key error"))).isTrue();
        assertThat(SkuIndexInitializer.isDuplicateData(new IllegalStateException("E11000"))).isFalse();
    }

    /** Definição diferente (85/86) também é "violação de integridade" para o Spring, mas não pode ser engolida. */
    @Test
    void conflictingIndexDefinitionIsNotDuplicateData() {
        RuntimeException optionsConflict = translated(85, "IndexOptionsConflict");

        assertThat(optionsConflict).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(SkuIndexInitializer.isDuplicateData(optionsConflict)).isFalse();
        assertThat(SkuIndexInitializer.isDuplicateData(translated(86, "IndexKeySpecsConflict"))).isFalse();
    }

    private static RuntimeException translated(int code, String message) {
        BsonDocument response = new BsonDocument("ok", new BsonInt32(0))
                .append("code", new BsonInt32(code))
                .append("errmsg", new BsonString(message));
        return new MongoExceptionTranslator()
                .translateExceptionIfPossible(new MongoCommandException(response, new ServerAddress()));
    }
}
