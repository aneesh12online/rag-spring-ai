package com.example.harborline.stores;

import com.example.harborline.common.MiniLm;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantVectorStoreTest {

    final AtomicReference<String> tenant = new AtomicReference<>();
    final TenantVectorStore store = new TenantVectorStore(Stores.simple(MiniLm.create()), tenant::get);

    @Test
    void a_tenant_sees_only_its_own_documents() {
        tenant.set("acme");
        store.add(List.of(new Document("Acme pays 9 euros per user.")));
        tenant.set("globex");
        store.add(List.of(new Document("Globex pays 11 euros per user.")));

        assertThat(store.search(query("What do we pay?", null))).singleElement()
                .extracting(Document::getText).asString().startsWith("Globex");
        // a filter of the caller cannot open the door
        assertThat(store.search(query("What do we pay?", "tenant == 'acme' || tenant == 'globex'"))).hasSize(1);

        tenant.set(null);
        assertThatThrownBy(() -> store.search(query("What do we pay?", null))).hasMessage("No tenant");
    }

    private static SearchRequest query(String text, String filter) {
        var request = SearchRequest.builder().query(text);
        return (filter == null ? request : request.filterExpression(filter)).build();
    }
}
