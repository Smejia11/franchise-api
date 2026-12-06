package com.example.franchise_api.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.franchise_api.dto.TopProductResponse;
import com.example.franchise_api.exception.BranchNotFoundException;
import com.example.franchise_api.exception.ConflictException;
import com.example.franchise_api.service.FranchiseService;

/** HTTP layer only: validation, status codes and the error body. The service is mocked. */
@WebMvcTest(FranchiseController.class)
class FranchiseControllerTest {

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private FranchiseService service;

	@Test
	void createsFranchise() throws Exception {
		mvc.perform(post("/v1/franchises").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Franquicia 1\"}"))
				.andExpect(status().isCreated());
	}

	@Test
	void rejectsBlankFranchiseName() throws Exception {
		mvc.perform(post("/v1/franchises").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("name: must not be blank"));
		verifyNoInteractions(service);
	}

	@Test
	void rejectsMalformedJson() throws Exception {
		mvc.perform(post("/v1/franchises").contentType(MediaType.APPLICATION_JSON).content("{\"name\":"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Malformed JSON request body"));
	}

	@Test
	void rejectsProductWithoutStockOrWithNegativeStock() throws Exception {
		mvc.perform(post("/v1/franchises/F/branches/B/products").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Hamburguesa\"}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("stock: must not be null"));
		mvc.perform(post("/v1/franchises/F/branches/B/products").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Hamburguesa\",\"stock\":-1}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("stock: must be greater than or equal to 0"));
		verifyNoInteractions(service);
	}

	@Test
	void rejectsNegativeStockInPath() throws Exception {
		mvc.perform(patch("/v1/franchises/F/branches/B/products/P/stock/-5")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("must be greater than or equal to 0"));
		verifyNoInteractions(service);
	}

	@Test
	void mapsNotFoundTo404() throws Exception {
		willThrow(new BranchNotFoundException("Norte")).given(service).updateProductStock("P", "F", "Norte", 3);
		mvc.perform(patch("/v1/franchises/F/branches/Norte/products/P/stock/3")).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("Not Found"))
				.andExpect(jsonPath("$.message").value("Branch not found with name Norte"));
	}

	@Test
	void mapsConflictsTo409() throws Exception {
		willThrow(new ConflictException("Branch Norte already exists in franchise F")).given(service)
				.addBranchToFranchise(any(), eq("F"));
		mvc.perform(post("/v1/franchises/F/branches").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Norte\"}")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Branch Norte already exists in franchise F"));

		willThrow(new DuplicateKeyException("E11000")).given(service).save(any());
		mvc.perform(post("/v1/franchises").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"F\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("A franchise with that name already exists"));
	}

	@Test
	void returnsTopProductPerBranch() throws Exception {
		given(service.getTopStockProducts("F")).willReturn(List.of(new TopProductResponse("Norte", "Perros", 800)));
		mvc.perform(get("/v1/franchises/F/branches/products/top")).andExpect(status().isOk())
				.andExpect(jsonPath("$[0].branch").value("Norte")).andExpect(jsonPath("$[0].product").value("Perros"))
				.andExpect(jsonPath("$[0].stock").value(800));
	}
}
