package com.accurateaccounts.app.models;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public class MarkDocumentsSeenRequest {
    @SerializedName("auth_id")
    private int authId;

    @SerializedName("documents")
    private List<DocRef> documents;

    public MarkDocumentsSeenRequest(int authId, List<DocRef> documents) {
        this.authId = authId;
        this.documents = documents;
    }

    public static class DocRef {
        @SerializedName("source")
        private String source;

        @SerializedName("doc_id")
        private int docId;

        public DocRef(String source, int docId) {
            this.source = source;
            this.docId = docId;
        }
    }
}
