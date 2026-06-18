package com.example.productsearch.api;

import com.example.productsearch.search.ReindexService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReindexController {

    private final ReindexService reindexService;

    public ReindexController(ReindexService reindexService) {
        this.reindexService = reindexService;
    }

    @PostMapping("/reindex")
    ReindexResponse reindex() {
        return reindexService.reindexAllProducts();
    }
}
