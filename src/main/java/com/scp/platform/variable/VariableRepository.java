package com.scp.platform.variable;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VariableRepository extends JpaRepository<Variable, Long> {

    List<Variable> findByTemplateVersionId(Long templateVersionId);
}
