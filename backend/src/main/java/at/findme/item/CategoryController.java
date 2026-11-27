package at.findme.item;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CategoryController {

    public record CategoryDto(String code, String nameDe, String nameEn) {
    }

    private final ItemCategoryRepository repo;

    public CategoryController(ItemCategoryRepository repo) {
        this.repo = repo;
    }

    @GetMapping("/api/categories")
    public List<CategoryDto> categories() {
        return repo.findByActiveTrueOrderBySortOrder().stream()
                .map(c -> new CategoryDto(c.getCode(), c.getNameDe(), c.getNameEn())).toList();
    }
}
