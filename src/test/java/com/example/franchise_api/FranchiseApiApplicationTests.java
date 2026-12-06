package com.example.franchise_api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

import com.example.franchise_api.model.Franchise;

/**
 * End-to-end tests against a real MongoDB started with Testcontainers. They need Docker: CI runs
 * them; on a machine without Docker they are reported as skipped.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class FranchiseApiApplicationTests {

	@Container
	@ServiceConnection
	static MongoDBContainer mongo = new MongoDBContainer("mongo:8");

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MongoTemplate mongoTemplate;

	@BeforeEach
	void cleanDatabase() {
		mongoTemplate.remove(new org.springframework.data.mongodb.core.query.Query(), Franchise.class);
	}

	@Test
	void contextLoads() {
	}

	@Test
	void franchiseNamesAreUnique() throws Exception {
		createFranchise("F").andExpect(status().isCreated());
		createFranchise("F").andExpect(status().isConflict());

		createFranchise("G").andExpect(status().isCreated());
		rename("/v1/franchises/G/update/name", "F").andExpect(status().isConflict());
		rename("/v1/franchises/Missing/update/name", "X").andExpect(status().isNotFound());
	}

	@Test
	void branchesAreUniqueWithinAFranchise() throws Exception {
		createFranchise("F");
		addBranch("F", "Norte").andExpect(status().isCreated());
		addBranch("F", "Norte").andExpect(status().isConflict());
		addBranch("Missing", "Norte").andExpect(status().isNotFound());

		addBranch("F", "Sur");
		rename("/v1/franchises/F/branches/Sur/update/name", "Norte").andExpect(status().isConflict());
		rename("/v1/franchises/F/branches/Sur/update/name", "Centro").andExpect(status().isNoContent());
		rename("/v1/franchises/F/branches/Oeste/update/name", "Este").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Branch not found with name Oeste"));
	}

	@Test
	void productsLifecycle() throws Exception {
		createFranchise("F");
		addBranch("F", "Norte");

		addProduct("F", "Norte", "Hamburguesa", 200).andExpect(status().isCreated());
		addProduct("F", "Norte", "Hamburguesa", 5).andExpect(status().isConflict());
		addProduct("F", "Oeste", "Hamburguesa", 5).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Branch not found with name Oeste"));

		mvc.perform(patch("/v1/franchises/F/branches/Norte/products/Hamburguesa/stock/3"))
				.andExpect(status().isNoContent());
		// Setting the same stock again is not an error.
		mvc.perform(patch("/v1/franchises/F/branches/Norte/products/Hamburguesa/stock/3"))
				.andExpect(status().isNoContent());
		mvc.perform(patch("/v1/franchises/F/branches/Norte/products/Pizza/stock/3")).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Product not found with name Pizza"));

		addProduct("F", "Norte", "Perro caliente", 10);
		rename("/v1/franchises/F/branches/Norte/products/Hamburguesa/update/name", "Perro caliente")
				.andExpect(status().isConflict());
		rename("/v1/franchises/F/branches/Norte/products/Pizza/update/name", "Arepa")
				.andExpect(status().isNotFound());
		rename("/v1/franchises/F/branches/Norte/products/Hamburguesa/update/name", "Arepa")
				.andExpect(status().isNoContent());

		mvc.perform(delete("/v1/franchises/F/branches/Norte/products/Arepa")).andExpect(status().isNoContent());
		mvc.perform(delete("/v1/franchises/F/branches/Norte/products/Arepa")).andExpect(status().isNotFound());
	}

	@Test
	void returnsTheProductWithMostStockPerBranch() throws Exception {
		createFranchise("F");
		addBranch("F", "Norte");
		addBranch("F", "Sur");
		addBranch("F", "Vacia");
		addProduct("F", "Norte", "Perros", 800);
		addProduct("F", "Norte", "Hamburguesa", 200);
		addProduct("F", "Sur", "Arepa", 50);

		mvc.perform(get("/v1/franchises/F/branches/products/top")).andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].branch").value("Norte"))
				.andExpect(jsonPath("$[0].product").value("Perros")).andExpect(jsonPath("$[0].stock").value(800))
				.andExpect(jsonPath("$[1].branch").value("Sur")).andExpect(jsonPath("$[1].product").value("Arepa"));
		mvc.perform(get("/v1/franchises/Missing/branches/products/top")).andExpect(status().isNotFound());
	}

	private ResultActions createFranchise(String name) throws Exception {
		return mvc.perform(post("/v1/franchises").contentType(MediaType.APPLICATION_JSON).content(json(name)));
	}

	private ResultActions addBranch(String franchise, String branch) throws Exception {
		return mvc.perform(post("/v1/franchises/{f}/branches", franchise).contentType(MediaType.APPLICATION_JSON)
				.content(json(branch)));
	}

	private ResultActions addProduct(String franchise, String branch, String product, int stock) throws Exception {
		return mvc.perform(post("/v1/franchises/{f}/branches/{b}/products", franchise, branch)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"" + product + "\",\"stock\":" + stock + "}"));
	}

	private ResultActions rename(String path, String newName) throws Exception {
		return mvc.perform(patch(path).contentType(MediaType.APPLICATION_JSON).content(json(newName)));
	}

	private static String json(String name) {
		return "{\"name\":\"" + name + "\"}";
	}
}
