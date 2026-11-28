# secure-api

API protegida por JWT do Keycloak. O `GET /veiculo/{placa}` exige a role
`objectrole`; ela pode ser atribuída como realm role ou como client role do
client configurado em `KEYCLOAK_CLIENT_ID` (padrão: `auth-api-test`).

Por padrão, a API valida tokens do realm `authtest` em `http://localhost:8080`.
Para outro ambiente, configure `KEYCLOAK_ISSUER_URI`,
`KEYCLOAK_JWK_SET_URI` e, se necessário, `KEYCLOAK_CLIENT_ID`.

Além da role, o usuário precisa ter uma permissão explícita para o recurso. O
nome de usuário vem da claim `preferred_username` e é resolvido em `app_users`.
A tabela `resource_permissions` associa `table_name`, `resource_id`,
`permission` (por exemplo `READ`, `UPDATE` ou `DELETE`) e `user_id`. Para `GET /veiculo/{placa}`, a API resolve a placa para o ID do veículo, valida
uma concessão `READ` desse ID na tabela `veiculo` e então carrega o registro pelo
ID; hierarquia e propriedade não concedem acesso implicitamente. A resposta
contém `id`, `placa`, `modelo` e `cor`.

Respostas de autorização: sem token, `407` com a mensagem `não há autenticação`;
sem a role exigida, `401` com `não autorizado a funcionalidade`; com role mas sem
acesso ao veículo, `403` com `não tem permissão de acessar o recurso`. Veículos
inexistentes continuam retornando `404`.
