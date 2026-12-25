package com.accurateaccounts.app.models;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public class DocumentUnseenSummaryResponse {
    @SerializedName("total_unseen")
    private int totalUnseen;

    @SerializedName("clients")
    private List<ClientUnseen> clients;

    @SerializedName("important_doc_ids")
    private List<Integer> importantDocIds;

    @SerializedName("other_doc_ids")
    private List<Integer> otherDocIds;

    public int getTotalUnseen() { return totalUnseen; }
    public List<ClientUnseen> getClients() { return clients; }
    public List<Integer> getImportantDocIds() { return importantDocIds; }
    public List<Integer> getOtherDocIds() { return otherDocIds; }

    public static class ClientUnseen {
        @SerializedName("client_id")
        private int clientId;

        @SerializedName("unseen_count")
        private int unseenCount;

        @SerializedName("important_doc_ids")
        private List<Integer> importantDocIds;

        @SerializedName("other_doc_ids")
        private List<Integer> otherDocIds;

        public int getClientId() { return clientId; }
        public int getUnseenCount() { return unseenCount; }
        public List<Integer> getImportantDocIds() { return importantDocIds; }
        public List<Integer> getOtherDocIds() { return otherDocIds; }
    }
}
