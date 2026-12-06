package com.example.franchise_api.service;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import com.example.franchise_api.dto.BranchesCreateDto;
import com.example.franchise_api.dto.FranchiseCreateDto;
import com.example.franchise_api.dto.ProductCreateDto;
import com.example.franchise_api.dto.TopProductResponse;
import com.example.franchise_api.dto.UpdateNameBranch;
import com.example.franchise_api.dto.UpdateNameFranchise;
import com.example.franchise_api.dto.UpdateNameProduct;
import com.example.franchise_api.exception.BranchNotFoundException;
import com.example.franchise_api.exception.ConflictException;
import com.example.franchise_api.exception.FranchiseNotFoundException;
import com.example.franchise_api.exception.ProductNotFoundException;
import com.example.franchise_api.mapper.BranchesMapper;
import com.example.franchise_api.mapper.FranchiseMapper;
import com.example.franchise_api.mapper.ProductMapper;
import com.example.franchise_api.model.Branch;
import com.example.franchise_api.model.Franchise;
import com.example.franchise_api.model.Product;
import com.example.franchise_api.repository.FranchiseRepository;

/**
 * Every write is a single atomic update whose filter also states the business rule (the branch
 * exists, the product name is free, ...). When nothing matches, {@link #explainNoMatch} reads the
 * document once to return a precise 404 or 409.
 */
@Service
public class FranchiseService {

	private static final String BRANCH = "branch";
	private static final String PRODUCT = "product";

	private final FranchiseRepository repository;
	private final FranchiseMapper mapper;
	private final BranchesMapper branchesMapper;
	private final MongoTemplate mongoTemplate;
	private final ProductMapper productMapper;

	public FranchiseService(FranchiseRepository repository, FranchiseMapper mapper, BranchesMapper branchesMapper,
			MongoTemplate mongoTemplate, ProductMapper productMapper) {
		this.repository = repository;
		this.mapper = mapper;
		this.branchesMapper = branchesMapper;
		this.mongoTemplate = mongoTemplate;
		this.productMapper = productMapper;
	}

	/** A duplicate name is rejected by the unique index (DuplicateKeyException → 409). */
	public FranchiseCreateDto save(FranchiseCreateDto dto) {
		Franchise saved = repository.save(mapper.toEntity(dto));
		return mapper.toDto(saved);
	}

	/** Renaming to an existing name is rejected by the unique index (409). */
	public void updateName(String franchiseName, UpdateNameFranchise dto) {
		if (dto.name().equals(franchiseName)) {
			findFranchise(franchiseName);
			return;
		}
		if (mongoTemplate.updateFirst(byName(franchiseName), new Update().set("name", dto.name()), Franchise.class)
				.getMatchedCount() == 0) {
			throw new FranchiseNotFoundException(franchiseName);
		}
	}

	public void addBranchToFranchise(BranchesCreateDto dto, String franchiseName) {
		Branch branch = branchesMapper.toEntity(dto);
		Query filter = query(where("name").is(franchiseName).and("branches.name").ne(branch.getName()));
		if (mongoTemplate.updateFirst(filter, new Update().push("branches", branch), Franchise.class)
				.getMatchedCount() == 0) {
			findFranchise(franchiseName);
			throw new ConflictException("Branch " + branch.getName() + " already exists in franchise " + franchiseName);
		}
	}

	public void updateNameBranch(String franchiseName, String branchName, UpdateNameBranch dto) {
		if (dto.name().equals(branchName)) {
			findBranch(findFranchise(franchiseName), branchName);
			return;
		}
		Query filter = query(where("name").is(franchiseName).and("branches.name").all(branchName).ne(dto.name()));
		Update update = new Update().set("branches.$[" + BRANCH + "].name", dto.name())
				.filterArray(where(BRANCH + ".name").is(branchName));
		if (mongoTemplate.updateFirst(filter, update, Franchise.class).getMatchedCount() == 0) {
			explainNoMatch(franchiseName, branchName, null,
					"Branch " + dto.name() + " already exists in franchise " + franchiseName);
		}
	}

	public void addProductToBranch(ProductCreateDto dto, String franchiseName, String branchName) {
		Product product = productMapper.toEntity(dto);
		Query filter = query(where("name").is(franchiseName).and("branches")
				.elemMatch(where("name").is(branchName).and("products.name").ne(product.getName())));
		Update update = new Update().push("branches.$[" + BRANCH + "].products", product)
				.filterArray(where(BRANCH + ".name").is(branchName));
		if (mongoTemplate.updateFirst(filter, update, Franchise.class).getMatchedCount() == 0) {
			explainNoMatch(franchiseName, branchName, null,
					"Product " + product.getName() + " already exists in branch " + branchName);
		}
	}

	public void deleteProductToBranch(String productName, String franchiseName, String branchName) {
		Update update = new Update().pull("branches.$[" + BRANCH + "].products", query(where("name").is(productName)))
				.filterArray(where(BRANCH + ".name").is(branchName));
		if (mongoTemplate.updateFirst(withProduct(franchiseName, branchName, productName), update, Franchise.class)
				.getMatchedCount() == 0) {
			explainNoMatch(franchiseName, branchName, productName, null);
		}
	}

	/** Compares matched documents, not modified ones: setting the same stock again is a success. */
	public void updateProductStock(String productName, String franchiseName, String branchName, Integer stock) {
		Update update = new Update().set("branches.$[" + BRANCH + "].products.$[" + PRODUCT + "].stock", stock)
				.filterArray(where(BRANCH + ".name").is(branchName))
				.filterArray(where(PRODUCT + ".name").is(productName));
		if (mongoTemplate.updateFirst(withProduct(franchiseName, branchName, productName), update, Franchise.class)
				.getMatchedCount() == 0) {
			explainNoMatch(franchiseName, branchName, productName, null);
		}
	}

	public void updateNameProduct(String franchiseName, String branchName, String productName,
			UpdateNameProduct dto) {
		if (dto.name().equals(productName)) {
			findProduct(findBranch(findFranchise(franchiseName), branchName), productName);
			return;
		}
		Query filter = query(where("name").is(franchiseName).and("branches")
				.elemMatch(where("name").is(branchName).and("products.name").all(productName).ne(dto.name())));
		Update update = new Update().set("branches.$[" + BRANCH + "].products.$[" + PRODUCT + "].name", dto.name())
				.filterArray(where(BRANCH + ".name").is(branchName))
				.filterArray(where(PRODUCT + ".name").is(productName));
		if (mongoTemplate.updateFirst(filter, update, Franchise.class).getMatchedCount() == 0) {
			explainNoMatch(franchiseName, branchName, productName,
					"Product " + dto.name() + " already exists in branch " + branchName);
		}
	}

	public List<TopProductResponse> getTopStockProducts(String franchiseName) {
		return findFranchise(franchiseName).getBranches().stream()
				.filter(branch -> branch.getProducts() != null && !branch.getProducts().isEmpty()).map(branch -> {
					Product top = branch.getProducts().stream().max(Comparator.comparingInt(Product::getStock))
							.orElseThrow();
					return new TopProductResponse(branch.getName(), top.getName(), top.getStock());
				}).toList();
	}

	private static Query byName(String franchiseName) {
		return query(where("name").is(franchiseName));
	}

	private static Query withProduct(String franchiseName, String branchName, String productName) {
		return query(where("name").is(franchiseName).and("branches")
				.elemMatch(where("name").is(branchName).and("products.name").is(productName)));
	}

	private Franchise findFranchise(String franchiseName) {
		Franchise franchise = mongoTemplate.findOne(byName(franchiseName), Franchise.class);
		if (franchise == null) {
			throw new FranchiseNotFoundException(franchiseName);
		}
		return franchise;
	}

	private static Branch findBranch(Franchise franchise, String branchName) {
		return franchise.getBranches().stream().filter(branch -> branchName.equals(branch.getName())).findFirst()
				.orElseThrow(() -> new BranchNotFoundException(branchName));
	}

	private static Product findProduct(Branch branch, String productName) {
		List<Product> products = Objects.requireNonNullElse(branch.getProducts(), List.of());
		return products.stream().filter(product -> productName.equals(product.getName())).findFirst()
				.orElseThrow(() -> new ProductNotFoundException(productName));
	}

	/**
	 * Called when an update matched nothing: throws 404 for the first missing level, otherwise 409
	 * with {@code conflictMessage}.
	 */
	private void explainNoMatch(String franchiseName, String branchName, String productName, String conflictMessage) {
		Branch branch = findBranch(findFranchise(franchiseName), branchName);
		if (productName != null) {
			findProduct(branch, productName);
		}
		throw new ConflictException(
				conflictMessage != null ? conflictMessage : "The resource was modified concurrently; retry the request");
	}
}
