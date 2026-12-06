# franchise-api

[![CI](https://github.com/Smejia11/franchise-api/actions/workflows/ci.yml/badge.svg)](https://github.com/Smejia11/franchise-api/actions/workflows/ci.yml)

API REST para gestionar **franquicias**, sus **sucursales** y los **productos** de cada sucursal con su
stock, y para consultar el producto con más stock de cada sucursal.

Java 21 · Spring Boot 4 · Spring Data MongoDB · Bean Validation · Docker · Testcontainers

## Contenido

- [Ejecutar](#ejecutar)
- [Modelo](#modelo)
- [Endpoints](#endpoints)
- [Errores](#errores)
- [Diseño](#diseño)
- [Pruebas](#pruebas)
- [Evidencias de la prueba técnica](#evidencias-de-la-prueba-técnica)

## Ejecutar

### Con Docker Compose

Levanta MongoDB y la API, sin configuración adicional:

```bash
git clone https://github.com/Smejia11/franchise-api.git
cd franchise-api
docker compose up --build
```

La API queda en `http://localhost:8080/v1`.

### En local

Requisitos: Java 21, Maven y un MongoDB en `localhost:27017`.

```bash
mvn spring-boot:run
```

### Otra base de datos (por ejemplo, MongoDB Atlas)

Define `SPRING_DATA_MONGODB_URI`, en el entorno o en un archivo `.env`, que no se versiona:

```bash
SPRING_DATA_MONGODB_URI="mongodb+srv://usuario:clave@cluster.example.mongodb.net/franchises"
```

## Modelo

Cada franquicia es un documento que contiene sus sucursales y sus productos:

```json
{
  "name": "Franquicia 1",
  "branches": [
    {
      "name": "Sucursal Norte",
      "products": [{ "name": "Hamburguesa", "stock": 200 }]
    }
  ]
}
```

Los nombres son únicos en su nivel:
- una franquicia por nombre, con un índice único;
- una sucursal por nombre dentro de su franquicia;
- un producto por nombre dentro de su sucursal.

## Endpoints

Base: `/v1/franchises`. Las franquicias, sucursales y productos se identifican por nombre en la URL.

| Método | Ruta | Cuerpo | Respuesta |
|---|---|---|---|
| `POST` | `/` | `{"name": "Franquicia 1"}` | `201` |
| `PATCH` | `/{franquicia}/update/name` | `{"name": "Nuevo"}` | `204` |
| `POST` | `/{franquicia}/branches` | `{"name": "Sucursal Norte"}` | `201` |
| `PATCH` | `/{franquicia}/branches/{sucursal}/update/name` | `{"name": "Nuevo"}` | `204` |
| `POST` | `/{franquicia}/branches/{sucursal}/products` | `{"name": "Hamburguesa", "stock": 200}` | `201` |
| `PATCH` | `/{franquicia}/branches/{sucursal}/products/{producto}/update/name` | `{"name": "Nuevo"}` | `204` |
| `PATCH` | `/{franquicia}/branches/{sucursal}/products/{producto}/stock/{stock}` | | `204` |
| `DELETE` | `/{franquicia}/branches/{sucursal}/products/{producto}` | | `204` |
| `GET` | `/{franquicia}/branches/products/top` | | `200` |

Ejemplo:

```bash
curl -X POST localhost:8080/v1/franchises/Franquicia%201/branches/Sucursal%20Norte/products \
  -H 'Content-Type: application/json' -d '{"name": "Hamburguesa", "stock": 200}'

curl localhost:8080/v1/franchises/Franquicia%201/branches/products/top
# [{"branch":"Sucursal Norte","product":"Hamburguesa","stock":200}]
```

`GET .../products/top` devuelve un elemento por sucursal con productos: el de mayor stock. Las
sucursales sin productos no aparecen.

## Errores

Todas las respuestas de error tienen la misma forma:

```json
{
  "timestamp": "2026-12-06T15:30:00Z",
  "status": 404,
  "error": "Not Found",
  "message": "Branch not found with name Sucursal Oeste"
}
```

| Código | Cuándo |
|---|---|
| `400` | Cuerpo inválido: nombre vacío, stock ausente o negativo, JSON mal formado. También un stock negativo en la ruta |
| `404` | No existe la franquicia, la sucursal o el producto. El mensaje dice cuál |
| `409` | El nombre ya existe en su nivel, al crear o al renombrar |

## Diseño

```
src/main/java/com/example/franchise_api/
├── controller/   # rutas, @Valid, códigos de estado
├── service/      # reglas de negocio sobre MongoTemplate
├── dto/          # entrada y salida, con Bean Validation
├── model/        # documentos de MongoDB
├── mapper/       # DTO ↔ modelo
└── exception/    # excepciones y @RestControllerAdvice
```

- **Escrituras atómicas.** Cada operación es un solo `updateFirst` sobre el documento de la
  franquicia. Usa `arrayFilters` (`branches.$[branch].products.$[product]`) para llegar al
  elemento anidado.
- **La regla va en el filtro.** Por ejemplo, "agregar el producto solo si la sucursal existe y el
  nombre está libre" es la condición de la misma actualización, así que no hay una ventana entre
  comprobar y escribir.
- **Errores precisos.** Si la actualización no coincide con nada, el servicio lee el documento
  una vez para devolver el 404 o el 409 correcto. Se compara `matchedCount`, no `modifiedCount`:
  poner el mismo stock otra vez es un éxito, no un error.
- **Validación en el borde.** Bean Validation en los DTO y en el stock de la ruta, con
  `@RestControllerAdvice` para un formato de error uniforme.
- **Configuración.** MongoDB local por defecto; `SPRING_DATA_MONGODB_URI` la cambia sin tocar el
  código.

## Pruebas

```bash
mvn verify
```

- **`FranchiseControllerTest`** (`@WebMvcTest`): validación, códigos de estado y formato de error,
  con el servicio simulado. No necesita base de datos.
- **`FranchiseApiApplicationTests`** (`@SpringBootTest`): flujos completos contra un MongoDB real
  levantado con **Testcontainers**. Necesitan Docker; sin Docker se marcan como omitidas. En CI
  (GitHub Actions) siempre corren, y el workflow falla si se omiten.

## Evidencias de la prueba técnica

<details>
<summary>Capturas de los criterios de aceptación (Postman y MongoDB)</summary>

---

### 2. Exponer endpoint para agregar una nueva franquicia

![Endpoint franquicia](https://github.com/user-attachments/assets/a5ed11b9-5dfb-4a65-b64a-02387dd474dd)

#### MongoDB
![MongoDB franquicia](https://github.com/user-attachments/assets/2c86b1e2-9810-4792-898e-35c565d8a79f)

---

### 3. Exponer endpoint para agregar una nueva sucursal a una franquicia

![Endpoint sucursal](https://github.com/user-attachments/assets/c21bc5e6-f3e2-4c63-b7b6-9edcbbfba996)

#### MongoDB
![MongoDB sucursal](https://github.com/user-attachments/assets/7a1623d9-2b31-4dbf-92d6-9cb87fae8bb6)

---

### 4. Exponer endpoint para agregar un nuevo producto a una sucursal

![Endpoint producto](https://github.com/user-attachments/assets/90553460-b93c-45d4-9901-1e08593e0a68)

#### MongoDB
![MongoDB producto](https://github.com/user-attachments/assets/7e6d03f3-7474-4b40-ae17-717e6179d1d0)

---

### 5. Exponer endpoint para eliminar un producto de una sucursal

![Endpoint delete producto](https://github.com/user-attachments/assets/713d52b9-4962-4fb7-9ede-d77f08f401b2)

#### MongoDB
![MongoDB delete producto](https://github.com/user-attachments/assets/7e485a40-c038-4ede-9e89-9bad3289e2be)

---

### 6. Exponer endpoint para modificar el stock de un producto

![Endpoint update stock](https://github.com/user-attachments/assets/3f005a47-83b2-4624-a1e4-feebcc83a006)

#### MongoDB
![MongoDB update stock](https://github.com/user-attachments/assets/467f32f3-495b-4b1f-a291-cac803f7f869)

---

### 7. Producto con mayor stock por sucursal para una franquicia

![Endpoint top stock](https://github.com/user-attachments/assets/a8db482e-a350-472a-8f7d-fdeb6a889920)

#### MongoDB

![MongoDB top stock](https://github.com/user-attachments/assets/2827bf80-3711-4eb7-ab87-f532a1b394a9)

---

### Plus: Endpoint para actualizar el nombre de una franquicia

#### Endpoint
![Update franchise name endpoint](https://github.com/user-attachments/assets/0c0c8e51-a693-4c00-9ed1-419570c759bf)

#### MongoDB
![MongoDB update franchise name](https://github.com/user-attachments/assets/ce2936b0-140e-40c8-b6a1-9a7aaba541c9)

### Plus: Endpoint para actualizar el nombre de una sucursal

#### Endpoint
![Update branch name endpoint](https://github.com/user-attachments/assets/a352dbfd-399e-4ffe-813f-875277b28a0d)

#### MongoDB
![MongoDB update branch name](https://github.com/user-attachments/assets/63026fa5-21fc-4979-a48f-f9b2210228fa)


### Plus: Endpoint para actualizar el nombre de un producto

#### Endpoint
![Update product name endpoint](https://github.com/user-attachments/assets/a8d92fdd-79c0-45b4-afe5-2b7f2df695b2)

#### MongoDB
![MongoDB update product name](https://github.com/user-attachments/assets/a6281cd6-614c-4f07-b1d2-79efbd001947)

</details>
