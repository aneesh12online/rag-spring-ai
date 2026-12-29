package com.example.harborline.stores;

import java.util.List;
import java.util.function.Supplier;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;

/** Puts the tenant on every write and into every search, so that no caller can forget it. */
public class TenantVectorStore {

    private final VectorStore delegate;
    private final Supplier<String> currentTenant;

    public TenantVectorStore(VectorStore delegate, Supplier<String> currentTenant) {
        this.delegate = delegate;
        this.currentTenant = currentTenant;
    }

    public void add(List<Document> documents) {
        String tenant = tenant();
        delegate.add(documents.stream().map(d -> d.mutate().metadata("tenant", tenant).build()).toList());
    }

    public List<Document> search(SearchRequest request) {
        var b = new FilterExpressionBuilder();
        Filter.Expression own = b.eq("tenant", tenant()).build();
        Filter.Expression wanted = request.getFilterExpression();
        // the group matters: without it, "a || b" of the caller could escape from the tenant condition
        Filter.Expression both = wanted == null ? own
                : new Filter.Expression(Filter.ExpressionType.AND, own, new Filter.Group(wanted));
        return delegate.similaritySearch(SearchRequest.from(request).filterExpression(both).build());
    }

    private String tenant() {
        String tenant = currentTenant.get();
        if (tenant == null || tenant.isBlank()) {
            throw new IllegalStateException("No tenant"); // never fall back to an unfiltered search
        }
        return tenant;
    }
}
