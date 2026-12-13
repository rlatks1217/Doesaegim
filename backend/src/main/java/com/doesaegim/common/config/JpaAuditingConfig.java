package com.doesaegim.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * 메인 클래스가 아니라 여기에 둔다. 메인 클래스에 두면 @WebMvcTest가
 * "JPA metamodel must not be empty"로 실패한다.
 * modifyOnCreate = false: 처음 넣을 때 update_dt를 NULL로 둔다.
 */
@Configuration
@EnableJpaAuditing(modifyOnCreate = false)
public class JpaAuditingConfig {
}
