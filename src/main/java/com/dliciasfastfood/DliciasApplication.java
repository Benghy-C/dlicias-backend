package com.dliciasfastfood;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.dliciasfastfood.entities.Empleado;
import com.dliciasfastfood.entities.EstadoEmpleado;
import com.dliciasfastfood.repositories.EmpleadoRepository;
import com.dliciasfastfood.repositories.EstadoEmpleadoRepository;

@SpringBootApplication

@EnableAsync
public class DliciasApplication {

	public static void main(String[] args) {
		// Railway corre en UTC: las fechas de pedidos, pagos y comprobantes deben estar en hora de Lima.
		java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Lima"));
		if (Boolean.getBoolean("dlicias.development")) {
			// DevTools recrea el contexto dentro del mismo proceso. Conserva la firma de las sesiones.
			System.getProperties().computeIfAbsent("dlicias.development.jwt-secret", property -> {
				byte[] key = new byte[32];
				new SecureRandom().nextBytes(key);
				return Base64.getEncoder().encodeToString(key);
			});
		}
		SpringApplication.run(DliciasApplication.class, args);
	}

	@Bean
	RestTemplate restTemplate() {
		return new RestTemplate();
	}

	@Bean
	WebMvcConfigurer webMvcConfigurer() {
		return new WebMvcConfigurer() {
			@Override
			public void addResourceHandlers(ResourceHandlerRegistry registry) {
				registry.addResourceHandler("/pdfs/**")
						.addResourceLocations("file:/C:/pdfs/");
			}
		};
	}

	@Bean
	@ConditionalOnProperty(name = "app.employees.reset-on-start", havingValue = "true", matchIfMissing = true)
	CommandLineRunner resetearEstadosAlIniciar(EmpleadoRepository empleadoRepo,
			EstadoEmpleadoRepository estadoRepo) {
		return args -> {
			EstadoEmpleado estadoInactivo = estadoRepo.findById(2).orElse(null);

			// Actualizar todos los empleados a estado "Inactivo"

			if (estadoInactivo != null) {
				List<Empleado> todos = empleadoRepo.findAll();

				for (Empleado emp : todos) {
					// Excluir el usuario 'sistema' del reseteo
					if (!emp.getUsuarioLogin().equalsIgnoreCase("sistema")) {
						emp.setEstado(estadoInactivo);
						empleadoRepo.save(emp);
					}

				}
			}
		};
	}
}
