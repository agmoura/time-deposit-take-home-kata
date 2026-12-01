package org.ikigaidigital.timedeposit.config;

import org.ikigaidigital.timedeposit.adapter.web.model.PlanTypeDto;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class WebConfiguration implements WebMvcConfigurer {

    /** Query parameters use the lowercase contract values ("basic"), not enum constant names. */
    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(String.class, PlanTypeDto.class, (Converter<String, PlanTypeDto>) PlanTypeDto::fromValue);
    }
}
